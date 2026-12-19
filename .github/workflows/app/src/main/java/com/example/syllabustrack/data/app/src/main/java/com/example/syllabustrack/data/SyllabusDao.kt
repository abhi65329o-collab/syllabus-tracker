package com.example.syllabustrack.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SyllabusDao {
    @Query("SELECT * FROM subjects ORDER BY id DESC")
    fun observeSubjects(): Flow<List<SubjectEntity>>

    @Insert
    suspend fun insertSubject(subject: SubjectEntity): Long

    @Update
    suspend fun updateSubject(subject: SubjectEntity)

    @Query("SELECT * FROM chapters WHERE subjectId = :subjectId")
    fun observeChapters(subjectId: Long): Flow<List<ChapterEntity>>

    @Insert
    suspend fun insertChapter(chapter: ChapterEntity): Long

    @Query("SELECT * FROM topics WHERE chapterId = :chapterId")
    fun observeTopics(chapterId: Long): Flow<List<TopicEntity>>

    @Insert
    suspend fun insertTopic(topic: TopicEntity): Long

    @Query("SELECT * FROM sub_topics WHERE topicId = :topicId")
    fun observeSubTopics(topicId: Long): Flow<List<SubTopicEntity>>

    @Insert
    suspend fun insertSubTopic(subTopic: SubTopicEntity): Long

    @Update
    suspend fun updateSubTopic(subTopic: SubTopicEntity)

    @Query("SELECT * FROM sub_topics")
    fun observeAllSubTopics(): Flow<List<SubTopicEntity>>

    @Query("SELECT * FROM revision_tasks ORDER BY dueEpochDay ASC")
    fun observeRevisions(): Flow<List<RevisionTaskEntity>>

    @Insert
    suspend fun insertRevisions(tasks: List<RevisionTaskEntity>)

    @Update
    suspend fun updateRevision(task: RevisionTaskEntity)

    @Query("SELECT * FROM targets ORDER BY dueEpochDay ASC")
    fun observeTargets(): Flow<List<TargetEntity>>

    @Insert
    suspend fun insertTarget(target: TargetEntity): Long

    @Update
    suspend fun updateTarget(target: TargetEntity)

    @Query("SELECT COALESCE(SUM(deltaPoints), 0) FROM point_ledger")
    fun observePointsBalance(): Flow<Int>

    @Query("SELECT * FROM point_ledger ORDER BY timestampMillis DESC")
    fun observeLedger(): Flow<List<PointTransactionEntity>>

    @Insert
    suspend fun insertTransaction(tx: PointTransactionEntity)

    @Query("SELECT * FROM rewards ORDER BY id DESC")
    fun observeRewards(): Flow<List<RewardEntity>>

    @Insert
    suspend fun insertReward(reward: RewardEntity)

    @Update
    suspend fun updateReward(reward: RewardEntity)
}
