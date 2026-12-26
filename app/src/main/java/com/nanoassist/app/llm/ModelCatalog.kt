package com.nanoassist.app.llm

import com.nanoassist.app.model.ModelSpec

/**
 * Verified public .litertlm model builds hosted by litert-community on Hugging Face.
 * Once downloaded once into app-private filesDir, models run 100% offline.
 */
object ModelCatalog {
    val recommended: List<ModelSpec> = listOf(
        ModelSpec(
            id = "qwen3-0.6b",
            displayName = "Qwen 3 0.6B (Fast & Light)",
            fileName = "Qwen3-0.6B.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm",
            expectedSizeBytes = 613_722_264L,
            minRamGb = 3,
            summary = "Tiny ~585 MB model ideal for quick offline Q&A, summaries, and older phones."
        ),
        ModelSpec(
            id = "gemma-4-e2b",
            displayName = "Gemma 4 E2B (Smarter)",
            fileName = "gemma-4-E2B-it.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
            expectedSizeBytes = 2_481_831_936L,
            minRamGb = 6,
            summary = "Google's ~2.3 GB on-device Gemma 4 model with stronger reasoning & tool use."
        )
    )
}
