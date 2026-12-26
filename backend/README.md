# ExpressMart backend

One Spring Boot service for products, accounts, the cart and orders. Data is stored in MySQL.

## Run it

You need Java 17 or newer, Maven, and MySQL running on port 3306.

1. Copy `.env.example` to `.env` and put your MySQL password in it.
2. Start the backend from this folder:

   ```powershell
   mvn spring-boot:run
   ```

3. Open <http://localhost:8081/api/products>. You should see 36 products.

The first start creates the `expressmart` database, its tables and the products.

## Test it

```powershell
mvn test
```

Tests use a temporary in-memory database, so they need no MySQL and never touch your data.

## API

Send the token from signup or login as `Authorization: Bearer <token>` where login is needed.

| Request | Login | What it does |
|---|---|---|
| `POST /api/auth/signup` | | `{"name", "email", "password"}` → token and user |
| `POST /api/auth/login` | | `{"email", "password"}` → token and user |
| `GET /api/auth/me` | yes | The logged-in user, with their demo money in `balance` |
| `GET /api/products` | | All products; add `?category=men`, `women` or `kid` to filter |
| `GET /api/products/{id}` | | One product |
| `GET /api/cart` | yes | The cart, with count and total |
| `POST /api/cart/items` | yes | `{"product_id", "size", "quantity"}` adds to the cart. Sizes: S, M, L, XL, XXL |
| `PUT /api/cart/items/{productId}/{size}` | yes | `{"quantity"}` sets the quantity; 0 removes it |
| `DELETE /api/cart/items/{productId}/{size}` | yes | Removes the product in that size |
| `POST /api/orders` | yes | Checkout: pays for the cart with demo money and turns it into an order. Send `{"promo_code"}` for a discount |
| `GET /api/promo-codes/check?code=` | | The code and its discount in percent, or "Invalid promo code" |
| `GET /api/orders` | yes | Your orders, newest first |
| `GET /api/orders/{id}` | yes | One of your orders |
| `GET /api/orders/{id}/invoice` | yes | The order's invoice, as a PDF |
| `POST /api/orders/{id}/cancel` | yes | Cancels an order that hasn't shipped, and refunds it |

Every account starts with $1000 of demo money. No real payments are taken.

The promo codes are `EXPRESS10` (10% off) and `EXPRESS20` (20% off). To add one, add it to `order/PromoCode.java`.

Errors come back as JSON, with a message to show the user in `detail`.

## Work in the background

Two things run on their own threads, so no customer waits for them:

- **Shipping** (`order/ShippingJob.java`, `@Scheduled`): every 10 seconds it ships orders placed more than 5 minutes
  ago, and delivers orders that shipped more than 5 minutes ago. Change the times in `application.properties`, or
  set `SHIP_AFTER=1m` and `DELIVER_AFTER=1m` in `.env`.
- **Invoices** (`order/InvoiceService.java`, `@Async`): makes the PDF right after checkout and saves it in the
  database. If it is missing, it is made when the customer asks for it.

Shipping, checkout and cancelling lock the customer's row first (`UserRepository.lockById`), so an order can't be shipped and
cancelled at the same moment.

## Tools for the order support assistant

The backend is also an MCP server, at `http://localhost:8081/mcp` (Streamable HTTP). An AI assistant connects
to it to look up orders. The code is in `order/OrderTools.java`.

| Tool | Inputs | What it does |
|---|---|---|
| `find_orders` | `status`, `product` (both optional) | The customer's orders, newest first. Lists up to 20 |
| `get_order` | `orderId` | One order, and whether it can still be cancelled |
| `cancel_order` | `orderId` | Cancels an order that hasn't shipped. The assistant asks the customer first |

Send the customer's login token, as for the API. The tools only ever use that customer's orders: the customer
comes from the token, never from the assistant.

## Changing the database

Tables are created by the files in `src/main/resources/db/migration`. Don't edit a file that has already
run: add a new one, such as `V9__add_reviews.sql`.
