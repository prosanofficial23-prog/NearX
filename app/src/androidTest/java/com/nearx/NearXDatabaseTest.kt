package com.nearx

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nearx.data.local.MessageEntity
import com.nearx.data.local.NearXDatabase
import com.nearx.domain.model.MessageContentType
import com.nearx.domain.model.MessageStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NearXDatabaseTest {
    private lateinit var db: NearXDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, NearXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun duplicateMessageIdIsIgnoredAtDatabaseBoundary() = runBlocking {
        val msg = MessageEntity(
            messageId = "dup-001",
            conversationId = "peer-a",
            isGroup = false,
            senderId = "peer-a",
            senderName = "Maya",
            recipientId = "local",
            type = MessageContentType.TEXT,
            text = "Trail clear",
            replyToMessageId = null,
            replyPreview = null,
            attachmentId = null,
            attachmentName = null,
            attachmentMime = null,
            attachmentSize = 0L,
            attachmentUri = null,
            attachmentDurationMs = 0L,
            reactionsJson = "[]",
            status = MessageStatus.DELIVERED,
            timestamp = 1000L,
            isEdited = false,
            isDeleted = false,
            isOutgoing = false,
            hopCount = 0,
            unreachableMembersJson = "[]"
        )
        db.messageDao().insertIgnore(msg)
        db.messageDao().insertIgnore(msg.copy(text = "Should be ignored"))

        val stored = db.messageDao().observeByConversation("peer-a").first()
        assertEquals(1, stored.size)
        assertEquals("Trail clear", stored.first().text)
    }
}
