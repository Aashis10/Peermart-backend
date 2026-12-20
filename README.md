# PeerMart Backend

REST API for **PeerMart**, a peer-to-peer (C2C) second-hand marketplace built for Nepal.
Users can list items, send purchase requests, reserve products, hand over items in person
using a one-time password (OTP), rate each other, and chat. Admins moderate the platform.

Built as a BIM 6th-semester project. The frontend (React + Tailwind) lives in a separate repository.

## Tech Stack

| Area | Technology |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 4.1.1 (Web MVC, Data JPA, Validation) |
| Security | Spring Security, JWT (jjwt 0.12.6), BCrypt |
| Database | PostgreSQL |
| Email | Spring Mail (Gmail SMTP) |
| Build tool | Maven (wrapper included) |

## Features

- **Authentication:** register, login, email verification, resend verification, separate admin login. Stateless JWT.
- **One account for buying and selling.** Roles: `USER`, `ADMIN`.
- **Products:** create, edit, delete, search and filter, search suggestions, multiple images per product (JPEG/PNG/WebP, max 5 MB each).
- **Categories:** seeded on startup (electronics, books, fashion, furniture, sports, and more).
- **Wishlist:** save and unsave products.
- **Purchase requests:** buyer requests, seller accepts or rejects.
- **Reservation:** accepting a request reserves the product for 72 hours.
- **OTP handover:** the buyer gets a handover OTP, and the seller verifies it at the physical meetup to complete the sale. The OTP is stored encrypted (AES-256-GCM). It is used only for handover, not for login.
- **Automatic expiry:** a scheduled job runs every minute and expires old reservations. Buyer and seller get a reminder 12 hours before expiry. After expiry the seller either confirms the sale or reopens the listing.
- **Ratings and reviews:** separate buyer and seller ratings, with a rating summary per user.
- **Chat:** conversations and messages between users, with unread counts.
- **In-app notifications:** list, unread count, mark as read, delete.
- **Reports:** users can report products, users, or general issues.
- **Admin panel API:** dashboard, user block/unblock, product remove/restore, category management, report resolve/dismiss.
- **Transaction history:** purchases and sales per user.

## Product Lifecycle

```
AVAILABLE -> RESERVED -> AWAITING_HANDOVER_CONFIRMATION -> SOLD
                 |
                 +-- (reservation expires) --> REQUIRES_REVIEW
                                                 |-- seller confirms sale --> SOLD
                                                 +-- seller reopens      --> AVAILABLE
```

## Project Structure

```
src/main/java/com/peermart/backend
├── config        # scheduling, async, category seeder
├── controller    # REST endpoints
├── service       # business logic
├── repository    # Spring Data JPA (+ Specifications for search/filter)
├── entity        # JPA entities and enums
├── dto           # request / response objects
├── security      # JWT service, JWT filter, SecurityConfig
├── event         # email events
└── exception     # global exception handler
```

## Getting Started

### Prerequisites
- Java 21
- PostgreSQL
- (Optional) A Gmail account with an App Password for sending emails

### 1. Clone
```bash
git clone https://github.com/Aashis10/<your-repo-name>.git
cd <your-repo-name>
```

### 2. Create the database
```sql
CREATE DATABASE peermart_db;
CREATE USER peermart_user WITH PASSWORD 'your_password';
GRANT ALL PRIVILEGES ON DATABASE peermart_db TO peermart_user;
```

### 3. Set environment variables

| Variable | Required | Purpose |
|---|---|---|
| `JWT_SECRET` | Yes | Secret used to sign JWTs (use a long random string) |
| `HANDOVER_OTP_SECRET` | Recommended | Key used to encrypt handover OTPs (has a dev default) |
| `MAIL_USERNAME` | For email | Gmail address |
| `MAIL_PASSWORD` | For email | Gmail App Password |
| `MAIL_FROM` | For email | "From" address |

```bash
export JWT_SECRET="change-me-to-a-long-random-string"
```

Also update the database username/password and `app.frontend.url` in
`src/main/resources/application.properties` to match your setup.

### 4. Run
```bash
./mvnw spring-boot:run
```
The API starts on `http://localhost:8080`. Tables are created automatically
and default categories are seeded on first run.

### 5. Test
```bash
./mvnw test
```

## API Overview

Base URL: `http://localhost:8080/api`. Send `Authorization: Bearer <token>` on protected routes.

| Module | Base path | Highlights |
|---|---|---|
| Auth | `/auth` | `POST /register`, `POST /login`, `POST /admin/login`, `GET /verify-email`, `POST /resend-verification` |
| Users | `/users` | `GET/PUT /me`, `/me/products`, `/me/purchases`, `/me/sales`, profile image upload/delete, public profile |
| Products | `/products` | CRUD, `GET /suggestions`, search and filter |
| Product images | `/products/{productId}/images` | upload (multipart), list, get, delete |
| Categories | `/categories` | list and get are public, create is admin only |
| Wishlist | `/wishlist` | add, list, remove |
| Purchase requests | `/purchase-requests` | send, `sent`, `received`, accept, reject, handover OTP, regenerate OTP, verify handover, confirm expired sale, reopen expired product |
| Reviews | `/reviews` | create, list by user, rating summary |
| Conversations | `/conversations` | start, list, unread count, messages, mark read |
| Notifications | `/notifications` | list, unread count, read, read-all, delete |
| Reports | `/reports` | create report |
| Admin | `/admin` | dashboard, users, products, categories, reports (admin role required) |

Public (no token): auth endpoints, category list, product images, public profiles, and user reviews.

## Security Notes

- Passwords are hashed with BCrypt.
- Sessions are stateless (JWT, 24-hour expiry).
- `/api/admin/**` requires the `ADMIN` role.
- Profile updates cannot change email, role, id, or creation date.
- Never commit real secrets. Use environment variables.

## Author

**Aashish Bhusal**: [@Aashis10](https://github.com/Aashis10)
