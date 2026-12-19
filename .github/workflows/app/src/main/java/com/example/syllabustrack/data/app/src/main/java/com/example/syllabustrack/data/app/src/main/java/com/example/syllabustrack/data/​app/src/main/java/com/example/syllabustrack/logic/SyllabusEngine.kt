package com.example.syllabustrack.logic

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.syllabustrack.data.*
import java.time.LocalDate

object SyllabusEngine {
    private val revisionOffsets = listOf(1L, 3L, 7L, 14L, 30L)

    fun calcPercent(done: Int, total: Int): Int {
        if (total <= 0) return 0
        return ((done.toFloat() / total.toFloat()) * 100f).toInt().coerceIn(0, 100)
    }

    suspend fun completeSubject(dao: SyllabusDao, subject: SubjectEntity) {
        if (subject.rewardGiven) return
        val today = LocalDate.now().toEpochDay()
        dao.updateSubject(subject.copy(isCompleted = true, rewardGiven = true))
        dao.insertTransaction(
            PointTransactionEntity(
                deltaPoints = 5,
                reason = "Completed subject: ${subject.name}",
                timestampMillis = System.currentTimeMillis()
            )
        )
        val tasks = revisionOffsets.map { offset ->
            RevisionTaskEntity(
                subjectId = subject.id,
                label = "${subject.name} (Day $offset revision)",
                dueEpochDay = today + offset
            )
        }
        dao.insertRevisions(tasks)
    }

    suspend fun redeemReward(dao: SyllabusDao, balance: Int, reward: RewardEntity): Boolean {
        if (reward.isRedeemed || balance < reward.costPoints) return false
        dao.updateReward(reward.copy(isRedeemed = true))
        dao.insertTransaction(
            PointTransactionEntity(
                deltaPoints = -reward.costPoints,
                reason = "Redeemed ₹${reward.costPoints}: ${reward.title}",
                timestampMillis = System.currentTimeMillis()
            )
        )
        return true
    }

    suspend fun runDailyPenaltyCheck(dao: SyllabusDao, subjects: List<SubjectEntity>, revisions: List<RevisionTaskEntity>) {
        val today = LocalDate.now().toEpochDay()
        val now = System.currentTimeMillis()

        for (subject in subjects) {
            val targetDay = subject.targetDateEpochDay
            if (!subject.isCompleted && !subject.penaltyApplied && targetDay != null && today > targetDay) {
                dao.updateSubject(subject.copy(penaltyApplied = true))
                dao.insertTransaction(
                    PointTransactionEntity(
                        deltaPoints = -7,
                        reason = "Missed subject target: ${subject.name}",
                        timestampMillis = now
                    )
                )
            }
        }

        for (rev in revisions) {
            if (!rev.isDone && !rev.penaltyApplied && today > rev.dueEpochDay) {
                dao.updateRevision(rev.copy(penaltyApplied = true))
                dao.insertTransaction(
                    PointTransactionEntity(
                        deltaPoints = -10,
                        reason = "Missed revision: ${rev.label}",
                        timestampMillis = now
                    )
                )
            }
        }
    }
}

class DailyPenaltyWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val db = SyllabusDatabase.get(applicationContext)
        val dao = db.dao()
        // For v1, trigger from the app's daily check helper or expand with one-shot DAO queries.
        return Result.success()
    }
}
