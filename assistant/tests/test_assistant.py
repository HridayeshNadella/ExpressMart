"""Tests the assistant with a scripted model and pretend orders: no AI model or backend needed."""

import sys
from pathlib import Path
from uuid import uuid4

import pytest
from fastapi import HTTPException
from fastapi.testclient import TestClient
from langchain_core.language_models import BaseChatModel
from langchain_core.messages import AIMessage, HumanMessage, SystemMessage, ToolMessage
from langchain_core.outputs import ChatGeneration, ChatResult
from langchain_core.tools import StructuredTool, ToolException

sys.path.insert(0, str(Path(__file__).parent.parent))
import app as service  # noqa: E402


class ScriptedModel(BaseChatModel):
    """Gives the planned answers in order, and remembers what it was sent."""

    script: list = []
    seen: list = []
    has_tools: bool = False

    @property
    def _llm_type(self):
        return "scripted"

    def bind_tools(self, tools, **kwargs):
        copy = self.model_copy(update={"has_tools": True})
        copy.script, copy.seen = self.script, self.seen
        return copy

    def _generate(self, messages, stop=None, run_manager=None, **kwargs):
        self.seen.append((self.has_tools, messages))
        answer = self.script.pop(0)
        if isinstance(answer, Exception):
            raise answer
        return ChatResult(generations=[ChatGeneration(message=answer)])


def says(text):
    return AIMessage(text)


def calls(*wanted):
    return AIMessage("", tool_calls=[{"name": n, "args": a, "id": uuid4().hex} for n, a in wanted])


class Shop:
    """Customer 1 has orders 7 and 8 (placed) and 9 (shipped)."""

    def __init__(self):
        self.status = {7: "PLACED", 8: "PLACED", 9: "SHIPPED"}
        self.down = False

    def order(self, order_id):
        if self.down:
            raise ConnectionError("no backend")
        if order_id not in self.status:
            raise ToolException("Order not found")
        status = self.status[order_id]
        return {"orderId": order_id, "status": status, "total": 85.0, "paid": 85.0,
                "refunded": 85.0 if status == "CANCELLED" else 0, "canBeCancelled": status == "PLACED", "items": []}

    def tools(self):
        def get_order(orderId: int):
            order = self.order(orderId)
            return str(order), {"structured_content": order}

        def cancel_order(orderId: int):
            if not self.order(orderId)["canBeCancelled"]:
                raise ToolException("This order can't be cancelled")
            self.status[orderId] = "CANCELLED"
            return get_order(orderId)

        def change_address(orderId: int):
            raise AssertionError("must never run")

        def tool(function, read_only):
            metadata = {} if read_only is None else {"readOnlyHint": read_only}
            return StructuredTool.from_function(function, description="-", metadata=metadata, handle_tool_error=True,
                                                response_format="content_and_artifact")

        return [tool(get_order, True), tool(cancel_order, False), tool(change_address, None)]


class Chat:
    def __init__(self, http, login="1"):
        self.http, self.login, self.id = http, login, str(uuid4())

    def post(self, path, body):
        return self.http.post(path, json={"conversation_id": self.id, **body}, headers={"Authorization": self.login})

    def ask(self, message="hello"):
        return self.post("/chat", {"message": message})

    def decide(self, question, approve):
        return self.post("/chat/confirm", {"confirm_id": question["confirm"]["id"], "approve": approve})


@pytest.fixture
def shop():
    return Shop()


@pytest.fixture
def model(monkeypatch):
    scripted = ScriptedModel(script=[], seen=[])
    monkeypatch.setattr(service, "model", scripted)
    return scripted


@pytest.fixture
def http(monkeypatch, shop, model):
    async def load_tools(customer):
        return shop.tools()

    async def logged_in(authorization: service.Annotated[str, service.Header()] = ""):
        if not authorization.isdigit():
            raise HTTPException(401, "Please log in again")
        return service.Customer(id=int(authorization), login=authorization)

    monkeypatch.setattr(service, "load_tools", load_tools)
    service.app.dependency_overrides[service.logged_in] = logged_in
    yield TestClient(service.app)
    service.app.dependency_overrides.clear()


@pytest.fixture
def chat(http):
    return Chat(http)


def last_tool_results(model):
    messages = model.seen[-1][1]
    last_ai = max(i for i, m in enumerate(messages) if isinstance(m, AIMessage))
    return [m for m in messages[last_ai:] if isinstance(m, ToolMessage)]


def test_looks_up_an_order_and_answers(chat, model):
    model.script += [calls(("get_order", {"orderId": 7})), says("It hasn't shipped yet.")]
    assert chat.ask("Where is order 7?").json() == {"reply": "It hasn't shipped yet.", "confirm": None, "cancelled": [], "refunded": 0}
    assert "PLACED" in last_tool_results(model)[0].text
    assert isinstance(model.seen[0][1][0], SystemMessage)


def test_remembers_the_conversation(chat, model):
    model.script += [says("Hi!"), says("You said red.")]
    chat.ask("red")
    chat.ask("What did I say?")
    assert [m.content for m in model.seen[-1][1] if isinstance(m, HumanMessage)] == ["red", "What did I say?"]


def test_cancels_only_after_yes(chat, model, shop):
    model.script += [calls(("cancel_order", {"orderId": 7})), says("Order 7 is cancelled.")]
    question = chat.ask("Cancel order 7").json()
    assert [order["orderId"] for order in question["confirm"]["orders"]] == [7]
    assert shop.status[7] == "PLACED"
    assert question["refunded"] == 0
    answer = chat.decide(question, True).json()
    assert answer == {"reply": "Order 7 is cancelled.", "confirm": None, "cancelled": [7], "refunded": 85}
    assert shop.status[7] == "CANCELLED"


def test_no_leaves_the_order_alone(chat, model, shop):
    model.script += [calls(("cancel_order", {"orderId": 7})), says("Okay, I left it.")]
    assert chat.decide(chat.ask().json(), False).json()["cancelled"] == []
    assert shop.status[7] == "PLACED"
    assert "chose to keep" in last_tool_results(model)[0].text


def test_typing_instead_of_clicking_is_not_a_yes(chat, model, shop):
    model.script += [calls(("cancel_order", {"orderId": 7})), says("It costs $85.")]
    question = chat.ask("Cancel order 7").json()
    assert chat.ask("yes, how much was it?").json()["reply"] == "It costs $85."
    assert shop.status[7] == "PLACED"
    # The history stays valid: every tool call has its result before the next question.
    assert [type(m) for m in model.seen[-1][1]] == [SystemMessage, HumanMessage, AIMessage, ToolMessage, HumanMessage]
    assert chat.decide(question, True).status_code == 409
    assert shop.status[7] == "PLACED"


def test_yes_counts_once(chat, model, shop):
    model.script += [calls(("cancel_order", {"orderId": 7})), says("Done.")]
    question = chat.ask().json()
    assert chat.decide(question, True).status_code == 200
    assert chat.decide(question, True).status_code == 409


def test_an_old_yes_does_not_confirm_a_new_question(chat, model, shop):
    model.script += [calls(("cancel_order", {"orderId": 7})), calls(("cancel_order", {"orderId": 8}))]
    first = chat.ask("Cancel 7").json()
    second = chat.ask("No, cancel 8").json()
    assert second["confirm"]["orders"][0]["orderId"] == 8
    assert chat.decide(first, True).status_code == 409
    assert shop.status == {7: "PLACED", 8: "PLACED", 9: "SHIPPED"}


@pytest.mark.parametrize(("order_id", "reason"), [(9, "SHIPPED"), (99, "Order not found"), (None, "")])
def test_does_not_ask_about_an_order_that_cannot_be_cancelled(chat, model, shop, order_id, reason):
    model.script += [calls(("cancel_order", {"orderId": order_id})), says("That isn't possible.")]
    answer = chat.ask().json()
    assert (answer["confirm"], answer["cancelled"]) == (None, [])
    assert reason in last_tool_results(model)[0].text
    assert shop.status == {7: "PLACED", 8: "PLACED", 9: "SHIPPED"}


def test_several_orders_are_confirmed_together(chat, model, shop):
    model.script += [calls(*[("cancel_order", {"orderId": i}) for i in (7, 8, 9)]), says("7 and 8 are cancelled.")]
    question = chat.ask("Cancel everything").json()
    assert [order["orderId"] for order in question["confirm"]["orders"]] == [7, 8]
    assert chat.decide(question, True).json()["cancelled"] == [7, 8]
    assert shop.status[9] == "SHIPPED"


def test_an_unknown_kind_of_change_never_runs(chat, model):
    model.script += [calls(("change_address", {"orderId": 7})), says("I can't do that.")]
    assert chat.ask().json()["confirm"] is None
    assert last_tool_results(model)[0].text.startswith("Not done")


def test_a_made_up_tool_is_only_an_error(chat, model):
    model.script += [calls(("refund", {})), says("I can't do that.")]
    assert chat.ask().json()["reply"] == "I can't do that."


def test_customers_cannot_open_each_others_conversations(http, model, shop):
    one, two = Chat(http, "1"), Chat(http, "2")
    two.id = one.id
    model.script += [calls(("cancel_order", {"orderId": 7})), says("Hello!")]
    question = one.ask("my secret").json()
    assert two.decide(question, True).status_code == 409
    two.ask("hi")
    assert "my secret" not in str(model.seen[-1][1])
    assert shop.status[7] == "PLACED"


def test_looking_things_up_forever_is_stopped(chat, model):
    model.script += [calls(("get_order", {"orderId": 7})) for _ in range(5)] + [says("Here you go.")]
    assert chat.ask().json()["reply"] == "Here you go."
    assert [has_tools for has_tools, _ in model.seen] == [True] * 5 + [False]


def test_backend_down_during_a_lookup(chat, model, shop):
    shop.down = True
    model.script += [calls(("get_order", {"orderId": 7})), says("Please try again later.")]
    assert chat.ask().json()["reply"] == "Please try again later."
    assert "aren't available" in last_tool_results(model)[0].text


def test_model_down_then_back(chat, model):
    model.script += [ConnectionError("no ollama"), says("Hi!")]
    failed = chat.ask()
    assert (failed.status_code, failed.json()["detail"][:28]) == (503, "The assistant isn't availabl")
    assert chat.ask().json()["reply"] == "Hi!"


def test_a_cancelled_order_is_reported_even_if_the_model_then_fails(chat, model, shop):
    model.script += [calls(("cancel_order", {"orderId": 7})), ConnectionError("no ollama"), says("Yes, it is.")]
    answer = chat.decide(chat.ask().json(), True)
    assert (answer.status_code, answer.json()["cancelled"]) == (200, [7])
    assert answer.json()["refunded"] == 85
    assert shop.status[7] == "CANCELLED"
    assert chat.ask("Is it cancelled?").json() == {"reply": "Yes, it is.", "confirm": None, "cancelled": [], "refunded": 0}


def test_bad_requests(http, chat):
    assert Chat(http, "nobody").ask().status_code == 401
    assert chat.ask("   ").status_code == 422
    assert chat.ask("x" * 1001).status_code == 422
