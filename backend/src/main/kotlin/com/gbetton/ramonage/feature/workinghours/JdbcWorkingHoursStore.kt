package com.gbetton.ramonage.feature.workinghours

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.time.LocalTime

@Repository
class JdbcWorkingHoursStore(
    private val jdbcClient: JdbcClient,
) : WorkingHoursStore {
    override fun find(): WorkingHours =
        jdbcClient
            .sql("SELECT morning_start, morning_end, afternoon_start, afternoon_end FROM working_hours")
            .query { rs, _ ->
                fun time(column: String) = rs.getObject(column, LocalTime::class.java)
                WorkingHours(
                    morning = WorkPeriod(time("morning_start"), time("morning_end")),
                    afternoon = WorkPeriod(time("afternoon_start"), time("afternoon_end")),
                )
            }.single()

    override fun save(
        hours: WorkingHours,
        by: String,
    ) {
        jdbcClient
            .sql(
                """
                UPDATE working_hours
                SET morning_start = :morningStart, morning_end = :morningEnd,
                    afternoon_start = :afternoonStart, afternoon_end = :afternoonEnd,
                    updated_by = :by, updated_at = now()
                """.trimIndent(),
            ).param("morningStart", hours.morning.start)
            .param("morningEnd", hours.morning.end)
            .param("afternoonStart", hours.afternoon.start)
            .param("afternoonEnd", hours.afternoon.end)
            .param("by", by)
            .update()
    }
}
