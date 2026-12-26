# ExpressMart

An online clothing shop with an AI assistant that helps customers with their orders. The shop is built with
React, Spring Boot and MySQL. The assistant uses LangGraph, LangChain and MCP, and runs on a free AI model on
your own computer.

![The ExpressMart home page](docs/images/home.jpg)

## What it does

- Browse 36 products for men, women and kids
- Sign up and log in
- Get $1000 of demo money when you sign up
- Add products to the cart in a chosen size, and pay for the order with demo money
- Use the promo code `EXPRESS10` for 10% off or `EXPRESS20` for 20% off. A code stays in the cart for 30 minutes
- Watch your orders ship and arrive by themselves, and download an invoice (PDF) for each
- See past orders, and cancel the ones that haven't shipped for a refund
- Ask the **Order help** chat about your orders, in your own words

This is a learning project: no real money is taken, and checkout doesn't ask for a delivery address.

## The order assistant

A customer can write "please cancel my denim jacket order". The assistant finds the order, then shows it with Yes and
No buttons. Nothing is cancelled until the customer clicks Yes.

![The assistant asks before it cancels an order](docs/images/order-help.jpg)

```mermaid
flowchart LR
    Shop["React shop<br/>with chat box"] -->|REST| Backend["Spring Boot<br/>backend"]
    Shop -->|chat| Assistant["Python assistant<br/>LangGraph + LangChain"]
    Assistant -->|MCP tools| Backend
    Assistant --> Model["Qwen 3.5 4B<br/>on Ollama"]
    Backend --> DB[("MySQL")]
```

- **The model can't cancel by itself.** LangGraph pauses before any change and waits for the customer's answer.
  This is a rule in the code, not a request in the prompt.
- **Customers only reach their own orders.** The backend takes the customer from the login token, never from
  what the model writes.
- **Customers confirm real data.** The order next to the Yes button comes from the database, not from the model.

The steps are in [`assistant/graph.py`](assistant/graph.py), and the MCP tools are in
[`OrderTools.java`](backend/src/main/java/com/expmart_back/backend/order/OrderTools.java).

## Built with

| Part | Technology |
|---|---|
| [`frontend`](frontend) | React 18, Vite, React Router |
| [`backend`](backend) | Java 17, Spring Boot 4, Spring Security with JWT, Spring AI MCP server, Flyway |
| [`assistant`](assistant) | Python, FastAPI, LangGraph, LangChain, Ollama |
| Database | MySQL 8 |

## Run it

You need Java 17+, Maven, MySQL 8, Node.js 18+, Python 3.11+ and [Ollama](https://ollama.com/download).
The commands are for PowerShell on Windows. Start each part in its own terminal, from the project folder.

**1. Backend.** Copy `backend/.env.example` to `backend/.env` and put your MySQL password in it. Then:

```powershell
cd backend
mvn spring-boot:run
```

The first start creates the database and adds the products.

**2. Frontend**

```powershell
cd frontend
npm install
npm run dev
```

**3. Assistant**

```powershell
cd assistant
ollama pull qwen3.5:4b
python -m venv .venv
.venv\Scripts\python -m pip install -r requirements.txt
.venv\Scripts\python -m uvicorn app:app --port 8000
```

Open <http://localhost:5173>, sign up, place an order and click **Order help**. The model is a 3.3 GB download.
Without a graphics card, the first answer can take about a minute and later ones are quicker. The shop also works
without the assistant.

## Test it

```powershell
cd backend
mvn test
```

```powershell
cd assistant
.venv\Scripts\python -m pytest
```

There are 49 backend tests and 19 assistant tests. They need no MySQL and no AI model.

More detail, including the full API: [backend README](backend/README.md) and
[assistant README](assistant/README.md).
