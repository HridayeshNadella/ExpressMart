"""The assistant's steps, as a LangGraph graph.

    model ──> tools ──> model ...        looking something up
      │
      └────> check ──> ask ──> tools     changing something: the customer has to say yes first
"""

from datetime import date

from langchain_core.messages import AIMessage, HumanMessage, SystemMessage, ToolMessage, trim_messages
from langgraph.graph import END, START, MessagesState, StateGraph
from langgraph.types import interrupt

MAX_LOOKUPS = 5  # rounds of tool calls for one question
MAX_HISTORY = 40  # messages the model gets to see

PROMPT = """You are the order support assistant of ExpressMart, an online clothing shop.
You help the logged-in customer with their own orders, using the tools.

Rules:
- Only state facts about orders that a tool returned in this conversation. Look it up again if unsure.
- When the customer asks to cancel, call cancel_order right away. If you don't know the order number, call
  find_orders and then call cancel_order in the same turn, without writing to the customer in between.
  Never ask whether to go ahead: calling cancel_order only makes the website show Yes and No buttons.
  Only if several orders match, ask which one they mean.
- An order is only cancelled if cancel_order returned the status CANCELLED. Otherwise say it wasn't.
- Customers pay with demo money, not real money. Cancelling an order refunds what they paid by itself, right away:
  "paid" is what they get back if they cancel, "refunded" is what they already got back. If "paid" is 0, nothing
  was paid and nothing comes back. There is no other way to get a refund.
- If an order has a "promoCode", "discount" is what the code took off: "unitPrice" is before it, "total" after it.
- Orders ship by themselves a few minutes after they are placed, and arrive a few minutes after that. "shippedAt" and
  "deliveredAt" say when, in UTC.
- Once an order has shipped it can't be cancelled, and the shop takes no returns. Then no money comes back: say so, and
  never promise a refund, a return or an exchange.
- For an invoice, tell the customer to click "Invoice" next to the order in My Orders.
- You can't change sizes or addresses, use a promo code on an order that is already placed, take payments or promise an exact arrival time. Say so.
- If the question isn't about their orders, say in one sentence that you can only help with orders.
- Answer in one to three short, friendly sentences. Plain text, no markdown. Prices are in dollars.

What a status means: PLACED = not shipped yet, can be cancelled. SHIPPED = on its way.
DELIVERED = has arrived. CANCELLED = cancelled.
Today is {today}."""

DECLINED = "Not cancelled: the customer chose to keep the order. Nothing was changed, and that is fine."
UNAVAILABLE = "Orders aren't available right now. Ask the customer to try again in a few minutes."


class State(MessagesState):
    to_confirm: list[dict]  # what the customer has to say yes to: {"call_id", "order"}
    refused: dict[str, str]  # tool call id -> why it can't be done
    approved: list[str]  # ids of the tool calls the customer said yes to


def build_graph(model, tools, checkpointer):
    by_name = {tool.name: tool for tool in tools}
    model_with_tools = model.bind_tools(tools)

    def only_reads(call):
        """Anything not marked as read-only by the Java backend needs the customer's yes."""
        tool = by_name.get(call["name"])
        return tool is None or (tool.metadata or {}).get("readOnlyHint") is True

    async def run_tool(call):
        tool = by_name.get(call["name"])
        if tool is None:
            return ToolMessage(f"There is no tool called {call['name']}.", tool_call_id=call["id"], status="error")
        try:
            return await tool.ainvoke({**call, "type": "tool_call"})
        except Exception:  # such as the backend being down
            return ToolMessage(UNAVAILABLE, tool_call_id=call["id"], name=call["name"], status="error")

    async def ask_model(state: State):
        messages = state["messages"]
        last_question = max(i for i, m in enumerate(messages) if isinstance(m, HumanMessage))
        rounds = sum(isinstance(m, AIMessage) for m in messages[last_question:])
        # After enough lookups the model has to answer with what it has.
        chosen = model if rounds >= MAX_LOOKUPS else model_with_tools
        history = trim_messages(messages, max_tokens=MAX_HISTORY, token_counter=len, strategy="last", start_on="human")
        prompt = SystemMessage(PROMPT.format(today=date.today().isoformat()))
        return {"messages": [await chosen.ainvoke([prompt, *history])]}

    def after_model(state: State):
        calls = state["messages"][-1].tool_calls
        if not calls:
            return END
        return "tools" if all(only_reads(call) for call in calls) else "check"

    async def check(state: State):
        """Looks up the real orders, so the customer confirms facts and not what the model says."""
        to_confirm, refused = [], {}
        for call in state["messages"][-1].tool_calls:
            if only_reads(call):
                continue
            lookup = {"name": "get_order", "args": {"orderId": call["args"].get("orderId")}, "id": call["id"]}
            result = await run_tool(lookup)
            order = (result.artifact or {}).get("structured_content")
            if call["name"] != "cancel_order" or result.status == "error" or not order:
                refused[call["id"]] = f"Not done: {result.text or UNAVAILABLE}"
            elif not order["canBeCancelled"]:
                refused[call["id"]] = f"Not done: this order can't be cancelled, its status is {order['status']}."
            else:
                to_confirm.append({"call_id": call["id"], "order": order})
        return {"to_confirm": to_confirm, "refused": refused, "approved": []}

    def ask_customer(state: State):
        if not state["to_confirm"]:
            return {}
        # The graph stops here and is saved. It goes on when the customer has clicked Yes or No.
        said_yes = interrupt({"orders": [item["order"] for item in state["to_confirm"]]})
        return {"approved": [item["call_id"] for item in state["to_confirm"]] if said_yes is True else []}

    async def run_tools(state: State):
        results = []
        for call in state["messages"][-1].tool_calls:
            if only_reads(call) or call["id"] in state.get("approved", []):
                results.append(await run_tool(call))
            else:
                reason = state.get("refused", {}).get(call["id"], DECLINED)
                results.append(ToolMessage(reason, tool_call_id=call["id"], name=call["name"], status="error"))
        return {"messages": results}

    graph = StateGraph(State)
    graph.add_node("model", ask_model)
    graph.add_node("check", check)
    graph.add_node("ask", ask_customer)
    graph.add_node("tools", run_tools)
    graph.add_edge(START, "model")
    graph.add_conditional_edges("model", after_model, ["tools", "check", END])
    graph.add_edge("check", "ask")
    graph.add_edge("ask", "tools")
    graph.add_edge("tools", "model")
    return graph.compile(checkpointer=checkpointer)
