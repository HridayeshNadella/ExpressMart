# ExpressMart order support assistant

A small Python service behind the "Order help" chat box on the site. It runs a free AI model on your own
computer with Ollama, and uses the Java backend's MCP tools to look up and cancel orders.

```
Chat box ──> app.py ──> graph.py (LangGraph) ──> Ollama model
                             └─ MCP ──> Java backend ──> MySQL
```

## Set it up once

You need Python 3.11 or newer and [Ollama](https://ollama.com/download). In this folder:

```powershell
ollama pull qwen3.5:4b
python -m venv .venv
.venv\Scripts\python -m pip install -r requirements.txt
```

## Run it

Start the backend and the frontend first, then:

```powershell
.venv\Scripts\python -m uvicorn app:app --port 8000
```

Log in on the site and click **Order help**. The first answer is the slowest, because the model has to load.

To use another model or other addresses, copy `.env.example` to `.env` and change it there.

## How it works

- `graph.py` has the steps. The model answers or picks a tool. Tools that only read run right away.
- Any other tool stops the graph (`interrupt`) until the customer has clicked Yes in the chat box. The order they
  confirm is looked up in the backend, not taken from what the model wrote. This is code, so the model can't skip it.
- `app.py` passes the customer's login on to the backend, which decides whose orders the tools can use.
- Conversations are kept in memory, so they are gone after a restart.

## Test it

```powershell
.venv\Scripts\python -m pytest
```

The tests use a scripted model and pretend orders, so they need neither Ollama nor the backend.
