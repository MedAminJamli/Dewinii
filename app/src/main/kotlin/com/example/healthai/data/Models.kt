package com.example.healthai.data

import java.util.UUID

data class PatientProfile(
    val name: String = "Margaret Thompson",
    val age: Int = 72,
    val gender: String = "Female",
    val email: String = "elderly.health@example.com",
    val preexistingConditions: List<String> = listOf("Hypertension", "Arthritis"),
    val allergies: String = "Penicillin"
)

data class DiagnosticRecord(
    val id: String = UUID.randomUUID().toString(),
    val date: Long = System.currentTimeMillis(),
    val condition: String,
    val confidence: Int,
    val urgency: String, // Low, Medium, High, Critical
    val recommendations: List<String>,
    val remedies: List<String>,
    val advisory: String,
    val symptoms: List<String>
)

data class Symptom(
    val id: String,
    val name: String,
    val description: String,
    val category: String,
    val isUrgent: Boolean = false
)
