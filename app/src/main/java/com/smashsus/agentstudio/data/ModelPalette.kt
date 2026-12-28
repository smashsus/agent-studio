package com.smashsus.agentstudio.data

/**
 * Colour identity for a model family. The app backdrop, buttons and the floating console tint
 * themselves from the active provider's palette.
 */
data class ModelPalette(
    val id: String,
    val label: String,
    val primary: Int,
    val secondary: Int,
    val tertiary: Int,
    val rainbow: Boolean = false
) {
    /** Gradient stops used by the UI and the floating console. */
    val colors: List<Int>
        get() = if (rainbow) RAINBOW else listOf(primary, secondary, tertiary)

    /** Ink colour that stays readable on top of [primary]. */
    val onPrimary: Int
        get() {
            val r = ((primary shr 16) and 0xFF) / 255f
            val g = ((primary shr 8) and 0xFF) / 255f
            val b = (primary and 0xFF) / 255f
            val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
            return if (lum > 0.6f) 0xFF14110C.toInt() else 0xFFFFFFFF.toInt()
        }

    companion object {
        val RAINBOW: List<Int> = listOf(
            0xFF4285F4, // blue
            0xFF9B72CB, // violet
            0xFFD96570, // coral
            0xFFF2A93B, // amber
            0xFF34A853  // green
        ).map { it.toInt() }

        // Closed / hosted families
        val OPENAI = ModelPalette("openai", "OpenAI", 0xFFF4F5F6.toInt(), 0xFFAEB6BD.toInt(), 0xFF66707A.toInt())
        val ANTHROPIC = ModelPalette("anthropic", "Anthropic Claude", 0xFFD97757.toInt(), 0xFFF0A27E.toInt(), 0xFF9C4E2F.toInt())
        val GEMINI = ModelPalette("gemini", "Google Gemini", 0xFF4285F4.toInt(), 0xFF9B72CB.toInt(), 0xFFD96570.toInt(), rainbow = true)
        val DEEPSEEK = ModelPalette("deepseek", "DeepSeek", 0xFF5B8CFF.toInt(), 0xFF8FB3FF.toInt(), 0xFF2F5BD8.toInt())
        val GROK = ModelPalette("grok", "xAI Grok", 0xFFE2E8F0.toInt(), 0xFF94A3B8.toInt(), 0xFF475569.toInt())

        // Open-weight families
        val LLAMA = ModelPalette("llama", "Meta Llama", 0xFF5CB8FF.toInt(), 0xFF8C7CFF.toInt(), 0xFF2E6BE6.toInt())
        val MISTRAL = ModelPalette("mistral", "Mistral", 0xFFFF9E3D.toInt(), 0xFFFFD166.toInt(), 0xFFFF6B4A.toInt())
        val QWEN = ModelPalette("qwen", "Qwen", 0xFFA78BFA.toInt(), 0xFF7C5CE6.toInt(), 0xFFD0BFFF.toInt())
        val GEMMA = ModelPalette("gemma", "Gemma", 0xFFF06FA8.toInt(), 0xFF9B72CB.toInt(), 0xFF5EB1FF.toInt())
        val PHI = ModelPalette("phi", "Microsoft Phi", 0xFF4FD1C5.toInt(), 0xFF7FE3D8.toInt(), 0xFF2B8A9A.toInt())
        val GLM = ModelPalette("glm", "Zhipu GLM", 0xFF4ADE80.toInt(), 0xFF86EFAC.toInt(), 0xFF15803D.toInt())
        val KIMI = ModelPalette("kimi", "Moonshot Kimi", 0xFFD9D4FF.toInt(), 0xFF9F97E8.toInt(), 0xFF5B54A8.toInt())
        val COHERE = ModelPalette("cohere", "Cohere Command", 0xFFFF8FA3.toInt(), 0xFF5EEAD4.toInt(), 0xFF39594D.toInt())

        // Local or unrecognised endpoint
        val COMMUNITY = ModelPalette("community", "Open model", 0xFF3EC6A8.toInt(), 0xFF8BD450.toInt(), 0xFF2A8F9E.toInt())
        val NEUTRAL = ModelPalette("neutral", "Neutral", 0xFFFF6B35.toInt(), 0xFFFF8A4C.toInt(), 0xFFF2C14E.toInt())
        val DEFAULT = NEUTRAL

        private val OPENAI_SERIES = Regex("(^|[/\\-_:])o[134]([/\\-_:]|$)")

        fun forModel(model: String, baseUrl: String = ""): ModelPalette {
            val m = model.trim().lowercase()
            val all = "$m ${baseUrl.trim().lowercase()}"
            if (m.isBlank() && all.isBlank()) return NEUTRAL
            return when {
                all.contains("gemma") -> GEMMA
                all.contains("gemini") || all.contains("generativelanguage.googleapis.com") || all.contains("palm") -> GEMINI
                all.contains("claude") || all.contains("anthropic") -> ANTHROPIC
                all.contains("deepseek") -> DEEPSEEK
                all.contains("llama") || all.contains("meta-llama") -> LLAMA
                all.contains("mistral") || all.contains("mixtral") || all.contains("codestral") ||
                    all.contains("magistral") || all.contains("pixtral") -> MISTRAL
                all.contains("qwen") || all.contains("qwq") -> QWEN
                all.contains("phi-") || all.contains("phi3") || all.contains("phi4") ||
                    all.contains("microsoft/phi") -> PHI
                all.contains("command") || all.contains("cohere") -> COHERE
                all.contains("glm") || all.contains("zhipu") -> GLM
                all.contains("kimi") || all.contains("moonshot") -> KIMI
                all.contains("grok") || all.contains("xai") -> GROK
                all.contains("chatgpt") || all.contains("openai") || all.contains("gpt") ||
                    all.contains("davinci") || OPENAI_SERIES.containsMatchIn(m) -> OPENAI
                else -> COMMUNITY
            }
        }
    }
}
