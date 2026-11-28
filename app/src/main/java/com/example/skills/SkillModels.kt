package com.example.skills

data class SkillDefinition(
    val id: String,
    val folderPath: String,
    val name: String,
    val description: String,
    val triggers: List<String>,
    val markdownContent: String,
    val bodyInstructions: String,
    val enabled: Boolean,
    val isBuiltIn: Boolean,
    val updatedAt: Long,
    val estimatedTokens: Long
)

data class ActivatedSkillInfo(
    val skillId: String,
    val name: String,
    val reason: String,
    val estimatedTokens: Long
)
