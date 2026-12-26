package com.example.data

import androidx.annotation.StringRes
import com.example.R

enum class NexiaMode(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    BALANCED(R.string.mode_balanced_name, R.string.mode_balanced_desc),
    CREATIVE(R.string.mode_creative_name, R.string.mode_creative_desc),
    CONCISE(R.string.mode_concise_name, R.string.mode_concise_desc),
    TUTOR(R.string.mode_tutor_name, R.string.mode_tutor_desc);

    companion object {
        fun fromName(name: String?): NexiaMode =
            entries.firstOrNull { it.name == name } ?: BALANCED
    }
}
