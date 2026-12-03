package com.example.data.model

enum class UserRole {
    ADMIN,
    MANAGER, // Reserved for future building manager expansion
    TENANT
}

enum class PaymentMethod {
    CASH,
    BKASH,
    NAGAD,
    ROCKET,
    BANK
}

enum class PaymentStatus {
    VERIFIED,
    PENDING,
    REJECTED
}

enum class InvoiceStatus {
    PAID,
    PARTIAL,
    DUE,
    OVERDUE
}

enum class ChatChannel {
    GROUP,
    PRIVATE
}

enum class NoticeCategory {
    GENERAL,
    WATER,
    ELECTRICITY,
    MAINTENANCE,
    URGENT
}
