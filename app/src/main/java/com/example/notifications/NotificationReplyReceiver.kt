package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.example.CampusMeshApplication
import com.example.data.db.MessageKind
import com.example.mesh.DmAction
import com.example.mesh.DmPayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NotificationReplyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val replyText = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(ChatNotificationManager.KEY_INLINE_REPLY)
            ?.toString()
            ?.trim()
            .orEmpty()
        val conversationId = intent.getStringExtra(ChatNotificationManager.EXTRA_CONVERSATION_ID)
            ?.takeIf { it.isNotBlank() }
            ?: return

        if (replyText.isEmpty()) return

        val pendingResult = goAsync()
        val app = context.applicationContext as? CampusMeshApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        val container = app.container
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val convo = container.chatRepository.getConversation(conversationId)
                val saved = container.chatRepository.sendMessage(
                    conversationId = conversationId,
                    body = replyText,
                    kind = MessageKind.TEXT,
                )
                container.chatRepository.markConversationRead(conversationId)

                val recipientSignKey = convo?.peerPubKeyBase64.orEmpty().ifBlank { conversationId }
                val recipientEncKey = convo?.peerEncPubKeyBase64?.takeIf { it.isNotBlank() }
                container.meshEngine.enqueueEncryptedDm(
                    recipientSignPubKey = recipientSignKey,
                    recipientEncPubKey = recipientEncKey,
                    dmPayload = DmPayload(
                        text = replyText,
                        senderName = container.cachedDisplayName.ifBlank { "Student" },
                        friendCode = container.cachedFriendCode,
                        kind = MessageKind.TEXT.name,
                        conversationHint = conversationId,
                        action = DmAction.MESSAGE,
                        messageId = saved.id,
                    ),
                    conversationId = conversationId,
                    messageId = saved.id,
                )
                ChatNotificationManager.cancelForConversation(context, conversationId)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
