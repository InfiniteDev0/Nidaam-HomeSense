# Nidaam HomeSense

A furniture e-commerce system with churn prediction and personalised recommendations.

| Part | Technology | Folder |
|---|---|---|
| Storefront and admin portal | Next.js 16, React 19, TypeScript, CSS | [frontend/](frontend/) |
| REST API | Java 17, Spring Boot 3.5, Spring Security (JWT), JPA, Spring Data MongoDB | [backend/](backend/) |
| AI / ML microservice | Python, scikit-learn, pandas, NumPy, FastAPI | [ml-service/](ml-service/) |
| Transactional data | MySQL | [database/mysql/](database/mysql/) |
| Catalogue, reviews, clickstream | MongoDB | [database/mongodb/](database/mongodb/) |
| Project report and design diagrams | HTML, Mermaid | [docs/](docs/) |

## Requirements

- JDK 17 or newer, and Maven 3.9 or newer
- Node.js 22 with pnpm (or npm)
- Python 3.12 or newer
- MySQL 8.0 or newer, running, with an account that can create databases and users
- MongoDB 6.0 or newer, running without authentication on `127.0.0.1:27017`, or set `MONGODB_URI` in `.env`
- Windows, macOS or Linux, with an i5 (9th generation) or better and at least 12 GB of RAM

## Run it

```
python manage.py setup
python manage.py start
```

`setup` asks for your MySQL root password, which it uses once and does not store. It then:

1. creates a `.env` file with random secrets;
2. installs the Python packages in `ml-service/.venv`;
3. creates the `nidaam_homesense` databases and two restricted MySQL accounts;
4. generates the demo data and writes the SQL dump file;
5. trains both machine-learning models;
6. installs and builds the storefront.

It takes about four minutes. To rebuild from scratch later, run `python manage.py setup --reset`, which replaces only the two `nidaam_homesense` databases.

Open <http://localhost:3030> once `start` reports that the system is running.

| Account | Email | Password |
|---|---|---|
| Administrator | `admin@nidaam.example` | `Admin@12345` |
| Customer with a long history | `amina@nidaam.example` | `Customer@123` |
| Customer drifting away | `hodan@nidaam.example` | `Customer@123` |

These accounts are for local demonstration. Change them in `.env` before showing the system on a shared network.

## Demonstration path

1. Sign in as **Amina**. The home page shows a **Recommended for you** carousel, with a reason on each pick.
2. Open a product to see specifications, live stock, ratings and **Similar items**. Save it for later, add it to the cart and check out.
3. Sign out, and sign in as the **administrator**. The dashboard shows sales, active users, churn rate and top categories.
4. Open **Customer churn**, filter to **High**, and read why each customer is at risk.
5. Search for `hodan@nidaam.example`, tick the customer and send a discount alert.
6. Open **Orders** to mark Amina's order delivered, and **Customers** to see a customer's history beside their churn score.
7. Open **Model health** for accuracy, precision, recall, ROC-AUC and Precision@5.
8. Sign in as **Hodan**. The discount alert is on the home page and the code works at checkout.

## Commands

| Command | Purpose |
|---|---|
| `python manage.py setup [--reset]` | First-time setup, or rebuild the databases |
| `python manage.py start` | Run the ML service, the API and the storefront. Logs go to `logs/` |
| `python manage.py train` | Retrain the models from the current data |
| `python manage.py test` | Run the Python and Java tests, and type-check and lint the storefront |
| `python manage.py smoke` | Run the end-to-end checks against the running system. It adds a few test records |
| `python manage.py start --compiled` | Run the compiled API and storefront from `dist/` instead of the source |
| `python manage.py photos [--list]` | Link the product photos in `photos/` to their products (`--list` writes the file name each product needs) |
| `python manage.py package` | Build the compiled code and the submission files in `submission/` |

## How it fits together

```
Browser ── HTTPS, http-only cookie ──> Next.js (pages, server actions)
                                          │
                                          │ REST + JWT bearer token (server to server)
                                          v
                                     Spring Boot API (RBAC, transactions)
                                      │        │
                      JPA / Spring Data        │ signed internal REST (HMAC-SHA256)
                                      │        v
                          MySQL   MongoDB <── FastAPI ML service (read-only database access)
                                                churn_model.pkl, recommender.pkl
```

- **The browser never talks to the API.** Next.js renders every page on the server and calls the API with the visitor's token, which lives in an http-only cookie.
- **The storefront never waits on the model.** Recommendation shelves stream in after the rest of the page, are cached for 60 seconds, and fall back to best sellers if the ML service is slow or down.
- **One feature implementation.** Training and live scoring call the same `build_features`, so the two cannot disagree.
- **Stock and orders live in different databases.** Checkout reserves stock atomically in MongoDB and returns it if the MySQL transaction fails. Cancelling an order returns the stock and refunds or voids its payment.

The API is documented at <http://127.0.0.1:8090/api/docs/ui> while the system runs. The full design, algorithm rationale, test cases, User Guide and Developer's Guide are in the eProject report in [docs/](docs/).

## Project layout

```
manage.py                    Setup, run and test commands
database/mysql/              Schema and SQL dump
database/mongodb/            Collection schemas and indexes
scripts/provision.py         Creates databases and accounts, loads demo data
scripts/seed/                Catalogue and customer behaviour simulation
scripts/smoke_test.py        End-to-end system test
scripts/photos.py            Links the files in photos/ to their products
photos/                      Product photos (see photos/README.md); products without one keep their drawing
ml-service/ml/               data_cleaning, feature_engineering, train_churn, train_recommender
ml-service/app/              FastAPI service
ml-service/models/           Trained .pkl models and metrics
ml-service/tests/            Python tests
backend/.../web/             REST controllers (store, account, admin)
backend/.../service/         Business logic
backend/.../repository/      Spring Data repositories
backend/.../model/           JPA entities and MongoDB documents
backend/.../security/        JWT issue and verification
frontend/src/app/            Pages: (store)/ for shoppers, admin/ for the portal
frontend/src/components/     Shared, store and admin components
frontend/src/lib/            API client, server actions, formatting, product art
docs/                        Project report and diagrams
```

## About the data

The store has no real sales history, so `scripts/seed/` simulates one: 20 products and 500 customers with orders, payments, wishlists, reviews and browsing behaviour. The simulated customers are history for the models, not accounts: only the three accounts above can sign in. Model metrics describe performance on this simulation. They show that the pipeline works; they do not predict results on real customers.

Checkout is simulated. No payment is taken and no card details are collected. Retention alerts appear on the site; no email is sent.
