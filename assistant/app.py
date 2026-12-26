"""The web service the chat box on the site talks to."""

import asyncio
import logging
import os
from collections import defaultdict
from typing import Annotated
from uuid import UUID

import httpx
from dotenv import load_dotenv
from fastapi import Depends, FastAPI, Header, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from langchain_core.messages import HumanMessage, ToolMessage
from langchain_mcp_adapters.client import MultiServerMCPClient
from langchain_ollama import ChatOllama
from langgraph.checkpoint.memory import InMemorySaver
from langgraph.types import Command
from pydantic import BaseModel, StringConstraints

from graph import DECLINED, build_graph

load_dotenv()
MODEL = os.getenv("MODEL", "qwen3.5:4b")
OLLAMA_URL = os.getenv("OLLAMA_URL", "http://localhost:11434")
BACKEND_URL = os.getenv("BACKEND_URL", "http://localhost:8081")
FRONTEND_URL = os.getenv("FRONTEND_URL", "http://localhost:5173")

log = logging.getLogger("uvicorn.error")

model = ChatOllama(
    model=MODEL,
    base_url=OLLAMA_URL,
    temperature=0,
    reasoning=False,  # much faster on a computer without a graphics card
    num_ctx=8192,
    num_predict=400,
    keep_alive="30m",
    client_kwargs={"timeout": 300},
)
conversations = InMemorySaver()  # forgotten when the assistant restarts
busy = defaultdict(asyncio.Lock)

app = FastAPI(title="ExpressMart order support assistant")
app.add_middleware(
    CORSMiddleware, allow_origins=[FRONTEND_URL], allow_methods=["POST"], allow_headers=["Authorization", "Content-Type"]
)


class Customer(BaseModel):
    id: int
    login: str  # the Authorization header, passed on to the Java backend


async def logged_in(authorization: Annotated[str, Header()] = "") -> Customer:
    """The Java backend decides whether the login is valid and whose it is."""
    try:
        async with httpx.AsyncClient(timeout=10) as http:
            response = await http.get(f"{BACKEND_URL}/api/auth/me", headers={"Authorization": authorization})
    except httpx.HTTPError:
        raise HTTPException(503, "Can't reach the shop right now. Please try again in a moment.")
    if response.status_code != 200:
        raise HTTPException(401, "Please log in again")
    return Customer(id=response.json()["id"], login=authorization)


async def load_tools(customer: Customer):
    """Gets the tools from the Java MCP server, tied to this customer's login."""
    server = {"transport": "streamable_http", "url": f"{BACKEND_URL}/mcp", "headers": {"Authorization": customer.login}}
    return await MultiServerMCPClient({"shop": server}).get_tools()


class Question(BaseModel):
    conversation_id: UUID
    message: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=1000)]


class Decision(BaseModel):
    conversation_id: UUID
    confirm_id: str
    approve: bool


class Answer(BaseModel):
    reply: str
    confirm: dict | None = None  # {"id", "orders"}: show Yes and No buttons
    cancelled: list[int] = []  # orders that really were cancelled just now
    refunded: float = 0  # what the customer got back for them


class Conversation:
    def __init__(self, customer, conversation_id, graph):
        self.graph = graph
        # The customer's id is part of the name, so nobody can open someone else's conversation.
        self.config = {"configurable": {"thread_id": f"{customer.id}:{conversation_id}"}}

    async def pending(self):
        state = await self.graph.aget_state(self.config)
        return state.interrupts[0] if state.interrupts else None

    async def leave_question_open(self):
        """The customer typed something instead of clicking Yes or No. That counts as a no."""
        state = await self.graph.aget_state(self.config)
        calls = state.values["messages"][-1].tool_calls
        results = [ToolMessage(DECLINED, tool_call_id=c["id"], name=c["name"], status="error") for c in calls]
        await self.graph.aupdate_state(self.config, {"messages": results}, as_node="tools")

    async def run(self, step) -> Answer:
        before = await self.graph.aget_state(self.config)
        seen = len(before.values.get("messages", []))
        failed = False
        try:
            await self.graph.ainvoke(step, self.config)
        except Exception:
            log.exception("The assistant couldn't answer")
            failed = True
        after = await self.graph.aget_state(self.config)
        messages = after.values.get("messages", [])[seen:]
        orders = [
            message.artifact["structured_content"]
            for message in messages
            if isinstance(message, ToolMessage) and message.name == "cancel_order" and message.status == "success"
        ]
        changes = {"cancelled": [order["orderId"] for order in orders], "refunded": sum(order["refunded"] for order in orders)}
        if failed:
            if orders:  # the order is cancelled, only the model's words about it are missing
                return Answer(reply="", **changes)
            raise HTTPException(503, "The assistant isn't available right now. Please try again in a moment.")
        if after.interrupts:
            question = after.interrupts[0]
            return Answer(reply="", confirm={"id": question.id, **question.value}, **changes)
        reply = messages[-1].text.strip()
        return Answer(reply=reply or "Sorry, I didn't get that. Could you say it another way?", **changes)


async def open_conversation(customer, conversation_id):
    try:
        tools = await load_tools(customer)
    except Exception:
        log.exception("The order tools couldn't be loaded")
        raise HTTPException(503, "Can't reach the shop right now. Please try again in a moment.")
    return Conversation(customer, conversation_id, build_graph(model, tools, conversations))


def lock(customer, conversation_id):
    """One question at a time in a conversation, so a double click can't do something twice."""
    conversation_lock = busy[f"{customer.id}:{conversation_id}"]
    if conversation_lock.locked():
        raise HTTPException(409, "I'm still working on your last message.")
    return conversation_lock


@app.post("/chat")
async def chat(question: Question, customer: Annotated[Customer, Depends(logged_in)]) -> Answer:
    async with lock(customer, question.conversation_id):
        conversation = await open_conversation(customer, question.conversation_id)
        if await conversation.pending():
            await conversation.leave_question_open()
        return await conversation.run({"messages": [HumanMessage(question.message)]})


@app.post("/chat/confirm")
async def confirm(decision: Decision, customer: Annotated[Customer, Depends(logged_in)]) -> Answer:
    async with lock(customer, decision.conversation_id):
        conversation = await open_conversation(customer, decision.conversation_id)
        question = await conversation.pending()
        if question is None or question.id != decision.confirm_id:
            raise HTTPException(409, "That question is no longer open. Please ask again.")
        return await conversation.run(Command(resume=decision.approve))
