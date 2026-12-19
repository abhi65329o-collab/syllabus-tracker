package com.example.syllabustrack.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "subjects")
data class SubjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isCompleted: Boolean = false,
    val rewardGiven: Boolean = false,
    val penaltyApplied: Boolean = false,
    val targetDateEpochDay: Long? = null,
    val totalStudySeconds: Long = 0
)

@Entity(tableName = "chapters")
data class ChapterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    val name: String
)

@Entity(tableName = "topics")
data class TopicEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val chapterId: Long,
    val name: String
)

@Entity(tableName = "sub_topics")
data class SubTopicEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val topicId: Long,
    val name: String,
    val isDone: Boolean = false
)

@Entity(tableName = "revision_tasks")
data class RevisionTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    val label: String,
    val dueEpochDay: Long,
    val isDone: Boolean = false,
    val penaltyApplied: Boolean = false
)

@Entity(tableName = "targets")
data class TargetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val period: String, // "DAILY", "WEEKLY", "MONTHLY"
    val title: String,
    val dueEpochDay: Long,
    val isCompleted: Boolean = false
)

@Entity(tableName = "point_ledger")
data class PointTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deltaPoints: Int, // +5, -7, -10, or negative for reward spend
    val reason: String,
    val timestampMillis: Long
)

@Entity(tableName = "rewards")
data class RewardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val costPoints: Int, // 1 point = ₹1
    val isRedeemed: Boolean = false
)
