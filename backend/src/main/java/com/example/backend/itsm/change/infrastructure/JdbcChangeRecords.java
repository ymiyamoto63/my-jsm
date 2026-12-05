package com.example.backend.itsm.change.infrastructure;

import com.example.backend.itsm.change.application.ChangeRecords;
import com.example.backend.itsm.change.domain.ChangeRecord;
import com.example.backend.itsm.change.domain.ChangeResult;
import com.example.backend.itsm.change.domain.ChangeReview;
import com.example.backend.itsm.change.domain.ChangeType;
import com.example.backend.servicedesk.request.domain.RequestId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcChangeRecords implements ChangeRecords {

    private final JdbcClient jdbc;

    JdbcChangeRecords(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ChangeRecord> find(RequestId change) {
        return jdbc.sql("""
                        SELECT emergency, rollback_plan, result, review_notes
                        FROM change_records WHERE request_id = :change
                        """)
                .param("change", change.value())
                .query(JdbcChangeRecords::record)
                .optional();
    }

    @Override
    public Map<RequestId, ChangeResult> findResults(List<RequestId> changes) {
        if (changes.isEmpty()) {
            return Map.of();
        }
        return jdbc
                .sql("""
                        SELECT request_id, result FROM change_records
                        WHERE request_id IN (:changes) AND result IS NOT NULL
                        """)
                .param("changes", changes.stream().map(RequestId::value).toList())
                .query((rs, row) -> Map.entry(
                        new RequestId(rs.getObject("request_id", UUID.class)),
                        ChangeResult.valueOf(rs.getString("result"))))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Override
    public void delete(RequestId change) {
        jdbc.sql("DELETE FROM change_records WHERE request_id = :change")
                .param("change", change.value())
                .update();
    }

    @Override
    public void save(RequestId change, ChangeRecord record) {
        jdbc.sql("""
                        INSERT INTO change_records (request_id, emergency, rollback_plan)
                        VALUES (:change, :emergency, :rollbackPlan)
                        ON CONFLICT (request_id) DO UPDATE
                        SET emergency = EXCLUDED.emergency,
                            rollback_plan = EXCLUDED.rollback_plan
                        """)
                .param("change", change.value())
                .param("emergency", record.type() == ChangeType.EMERGENCY)
                .param("rollbackPlan", record.rollbackPlan())
                .update();
    }

    @Override
    public void saveReview(RequestId change, ChangeReview review) {
        jdbc.sql("""
                        INSERT INTO change_records (request_id, emergency, rollback_plan, result, review_notes)
                        VALUES (:change, false, '', :result, :notes)
                        ON CONFLICT (request_id) DO UPDATE
                        SET result = EXCLUDED.result,
                            review_notes = EXCLUDED.review_notes
                        """)
                .param("change", change.value())
                .param("result", review.result().name())
                .param("notes", review.notes())
                .update();
    }

    private static ChangeRecord record(ResultSet rs, int row) throws SQLException {
        String result = rs.getString("result");
        return new ChangeRecord(
                rs.getBoolean("emergency") ? ChangeType.EMERGENCY : ChangeType.NORMAL,
                rs.getString("rollback_plan"),
                result == null ? null : new ChangeReview(ChangeResult.valueOf(result), rs.getString("review_notes")));
    }
}
