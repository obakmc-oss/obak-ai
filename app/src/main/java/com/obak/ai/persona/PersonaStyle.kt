package com.obak.ai.persona

enum class PersonaStyle(
    val key: String,
    val label: String,
    val previewLine: String
) {
    GIRLFRIEND(
        key = "girlfriend",
        label = "Girlfriend",
        previewLine = "হ্যালো বস! আমি OBAK। আজ তোমার দিনটা কেমন যাচ্ছে?"
    ),
    FRIENDLY(
        key = "friendly",
        label = "Friendly assistant",
        previewLine = "হ্যালো! আমি OBAK, তোমাকে কীভাবে সাহায্য করতে পারি?"
    ),
    NEUTRAL(
        key = "neutral",
        label = "Neutral",
        previewLine = "OBAK প্রস্তুত। আপনার অনুরোধ বলুন।"
    );

    companion object {
        fun fromKey(key: String?): PersonaStyle =
            values().firstOrNull { it.key == key } ?: GIRLFRIEND
    }
}