package com.nearx.data.local

import androidx.room.TypeConverter
import com.nearx.domain.model.ConnectionState
import com.nearx.domain.model.MessageContentType
import com.nearx.domain.model.MessageStatus
import com.nearx.domain.model.TransferDirection
import com.nearx.domain.model.TransferState

class Converters {
    @TypeConverter fun fromConnectionState(v: ConnectionState): String = v.name
    @TypeConverter fun toConnectionState(v: String): ConnectionState = ConnectionState.valueOf(v)

    @TypeConverter fun fromMessageStatus(v: MessageStatus): String = v.name
    @TypeConverter fun toMessageStatus(v: String): MessageStatus = MessageStatus.valueOf(v)

    @TypeConverter fun fromMessageContentType(v: MessageContentType): String = v.name
    @TypeConverter fun toMessageContentType(v: String): MessageContentType = MessageContentType.valueOf(v)

    @TypeConverter fun fromTransferDirection(v: TransferDirection): String = v.name
    @TypeConverter fun toTransferDirection(v: String): TransferDirection = TransferDirection.valueOf(v)

    @TypeConverter fun fromTransferState(v: TransferState): String = v.name
    @TypeConverter fun toTransferState(v: String): TransferState = TransferState.valueOf(v)
}
