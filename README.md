# Banking Queue Simulator

A premium enterprise-level Banking Queue Management System built with **Java** (backend) and a professional HTML/CSS/JS frontend.

## 🏦 Features
- ✅ VIP Priority Queue (PriorityQueue)
- ✅ Normal FIFO Queue (LinkedList)
- ✅ Token Generation (V001, N101...)
- ✅ Customer Add / Remove / Search
- ✅ Serve Next Customer per Counter
- ✅ Live Queue Analytics Dashboard
- ✅ Secure Login (5-attempt lockout)
- ✅ Transaction History
- ✅ Premium Banking UI

## 🛠️ Tech Stack
- **Backend**: Pure Java (OOP, Collections, Exception Handling)
- **Frontend**: HTML, CSS, JavaScript (Single Page App)
- **Server**: Java built-in HTTP Server

## 🚀 How to Run

### Prerequisites
- Java JDK 11 or above

### Steps
```bash
# 1. Compile
javac -cp src -d bin src/banking/*.java

# 2. Run
java -cp bin banking.Main

# 3. Open Browser
# Go to: http://localhost:8080
```

## 🔐 Login Credentials
| Role | Username | Password |
|------|----------|----------|
| Admin | admin | Admin@123 |
| Manager | manager | Manager@456 |
| Teller | teller1 | Teller@001 |
| Guest | guest | Guest@2024 |

## 📁 Project Structure
```
anti/
├── src/banking/
│   ├── Main.java
│   ├── Customer.java
│   ├── CustomerType.java
│   ├── ServiceType.java
│   ├── TokenGenerator.java
│   ├── CustomerService.java
│   ├── VIPQueueManager.java
│   ├── QueueManager.java
│   ├── ReportService.java
│   ├── Teller.java
│   ├── QueueException.java
│   └── BankingHttpServer.java
└── web/
    ├── index.html
    ├── style.css
    └── script.js
```

## 📸 UI Design
- Premium light theme (HDFC / ICICI / Axis Bank style)
- Glassmorphism cards
- Smooth animations
- Live queue analytics with progress bars
- Responsive layout

---
*Built with ❤️ — Apex Trust Banking Queue Simulator*
