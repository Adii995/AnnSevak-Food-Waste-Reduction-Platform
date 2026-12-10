<div align="center">

# 🌱 AnnSevak

### Food Rescue & Waste Reduction Platform

**Rescue surplus food. Connect communities. Reduce waste.**

![Java](https://img.shields.io/badge/Java-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring_Security-6DB33F?style=for-the-badge&logo=springsecurity&logoColor=white)
![Thymeleaf](https://img.shields.io/badge/Thymeleaf-005F0F?style=for-the-badge&logo=thymeleaf&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-4479A1?style=for-the-badge&logo=mysql&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)

[**🌐 Live Website**](https://annsevak-food-waste-reduction-platform.onrender.com/) &nbsp;•&nbsp;
[**✨ Features**](#-features) &nbsp;•&nbsp;
[**🧰 Tech Stack**](#-technology-stack) &nbsp;•&nbsp;
[**🔄 App Flow**](#-application-flow)

</div>

---

## 📌 About the Project

Every day, perfectly usable food is wasted while many community organizations struggle to find enough food.

**AnnSevak** bridges this gap. It is a Java Spring Boot web application that connects **food donors** with **recipient organizations**, so surplus food reaches people who need it instead of going to waste.

> 🎯 **Our goal:** Rescue surplus food, simplify food sharing and build a more responsible community.

### 💡 How It Works

| 1️⃣ Donate | 2️⃣ Request | 3️⃣ Approve | 4️⃣ Collect |
| :---: | :---: | :---: | :---: |
| Donor publishes surplus food | Recipient requests a listing | Donor accepts or rejects | Recipient collects the food |

## 👥 User Roles

| Role | What they can do |
| :--- | :--- |
| 🍽️ **Donor** | Register, publish surplus food listings and manage food requests |
| 🤝 **Recipient** | Browse available food, submit requests and track collection |
| 🛡️ **Admin** | Review organization registrations, manage accounts and handle complaints |

## ✨ Features

### 🍲 Food Management
- Publish listings with food name, type, quantity, dates and pickup information
- Browse available food and submit requests
- Accept or reject requests as a donor
- Track the food collection workflow

### 🔐 Authentication & Security

| Feature | Details |
| :--- | :--- |
| Access control | Role-based access for Admin, Donor and Recipient |
| Password protection | BCrypt hashing, forgot and reset password |
| Bot protection | Google reCAPTCHA v2 |
| Abuse prevention | Login and signup rate limiting, account lockout |
| Admin 2FA | TOTP with QR code setup |
| Sessions | Secure session cookie configuration |

### 🛡️ Administration
- Approve or reject organization registrations
- Manage user accounts and their status
- Review and manage complaints
- Dedicated admin dashboard

### 📍 Location & Interface
- Interactive location picker using Leaflet and OpenStreetMap
- Browser Geolocation API support
- Responsive Thymeleaf UI with a light green theme

## 🧰 Technology Stack

| Layer | Technologies |
| :--- | :--- |
| **Language** | Java |
| **Backend** | Spring Boot, Spring MVC |
| **Security** | Spring Security, BCrypt, TOTP |
| **Persistence** | Spring Data JPA, Hibernate |
| **Database** | MySQL / TiDB Cloud |
| **Frontend** | Thymeleaf, HTML5, CSS3, JavaScript |
| **Maps** | Leaflet.js, OpenStreetMap |
| **CAPTCHA** | Google reCAPTCHA v2 |
| **Email** | Brevo API |
| **Build Tool** | Maven |

## 🔄 Application Flow

```mermaid
flowchart TD
    A([User opens AnnSevak]) --> B[Register]
    B --> C[Account pending approval]
    C --> D{Admin decision}
    D -->|Rejected| E([Account rejected])
    D -->|Approved| F[Login]
    F --> G{Account type}

    G -->|Donor| H[Donor Dashboard]
    G -->|Recipient| I[Recipient Dashboard]

    H --> J[Publish surplus food]
    J --> K[Available food listings]
    I --> K
    K --> L[Submit food request]
    L --> M{Donor decision}
    M -->|Reject| N([Request rejected])
    M -->|Accept| O[Request accepted]
    O --> P([Food collected])

    Q([Admin login with 2FA]) --> R[Admin Dashboard]
    R --> D
    R --> S[Manage user accounts]
    R --> T[Review complaints]
    H --> U[Submit complaint]
    I --> U
    U --> T

    classDef green fill:#d8f3dc,stroke:#2d6a4f,color:#1b4332
    class A,P,Q green
```

## 👨‍💻 Developer

<div align="center">

**Aditya Kumar**

[![GitHub](https://img.shields.io/badge/GitHub-Adii995-181717?style=for-the-badge&logo=github)](https://github.com/Adii995)

---

⭐ **If you like this project, please give it a star!** ⭐

**AnnSevak: Prevent surplus food from going to waste. 🌱**

Built with ❤️ by Aditya Kumar

</div>
