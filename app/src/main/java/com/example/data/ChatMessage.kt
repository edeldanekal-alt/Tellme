package com.example.data

enum class AttachmentType {
    NONE,
    VOICE,
    IMAGE,
    VIDEO,
    OFFICE,
    AUDIO,
    FILE;

    companion object {
        fun fromWire(value: String?): AttachmentType {
            return entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: NONE
        }
    }
}

data class ChatAttachment(
    val type: AttachmentType = AttachmentType.NONE,
    val fileName: String = "",
    val mimeType: String = "",
    val dataBase64: String = "",
    val sizeBytes: Long = 0L,
    val durationSec: Int = 0
)

data class ChatMessage(
    val id: String,
    val sender: String,
    val text: String,
    val timestampMillis: Long,
    val formattedTime: String,
    val isPending: Boolean = false,
    val attachment: ChatAttachment? = null,
    val deliveryState: MessageDeliveryState = if (isPending) {
        MessageDeliveryState.PENDING
    } else {
        MessageDeliveryState.DELIVERED_DOUBLE_GRAY
    }
)

data class ForwardPayload(
    val text: String,
    val attachment: ChatAttachment? = null
)
