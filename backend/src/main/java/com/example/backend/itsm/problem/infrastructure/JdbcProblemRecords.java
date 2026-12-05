package com.example.backend.itsm.problem.infrastructure;

import com.example.backend.itsm.problem.application.ProblemRecords;
import com.example.backend.itsm.problem.domain.ProblemRecord;
import com.example.backend.platform.itservice.domain.ItServiceKey;
import com.example.backend.servicedesk.request.domain.RequestId;
import com.example.backend.servicedesk.request.domain.RequestKey;
import com.example.backend.shared.domain.SearchTerms;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcProblemRecords implements ProblemRecords {

    private static final String SELECT = """
            SELECT pp.key AS problem_service, p.number AS problem_number,
                   m.root_cause, m.workaround, m.known_error,
                   cp.key AS change_service, c.number AS change_number
            FROM problem_records m
            JOIN service_requests p ON p.id = m.request_id
            JOIN services pp ON pp.id = p.service_id
            LEFT JOIN service_requests c ON c.id = m.fix_change_id
            LEFT JOIN services cp ON cp.id = c.service_id
            """;

    private final JdbcClient jdbc;

    JdbcProblemRecords(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ProblemRecord> find(RequestId problem) {
        return jdbc.sql(SELECT + " WHERE m.request_id = :problem")
                .param("problem", problem.value())
                .query(JdbcProblemRecords::record)
                .optional();
    }

    @Override
    public void delete(RequestId problem) {
        jdbc.sql("DELETE FROM problem_records WHERE request_id = :problem")
                .param("problem", problem.value())
                .update();
    }

    @Override
    public void save(RequestId problem, ProblemRecord record, @Nullable RequestId fixChange) {
        jdbc.sql("""
                        INSERT INTO problem_records (request_id, root_cause, workaround, known_error, fix_change_id)
                        VALUES (:problem, :rootCause, :workaround, :knownError, :fixChange)
                        ON CONFLICT (request_id) DO UPDATE
                        SET root_cause = EXCLUDED.root_cause,
                            workaround = EXCLUDED.workaround,
                            known_error = EXCLUDED.known_error,
                            fix_change_id = EXCLUDED.fix_change_id
                        """)
                .param("problem", problem.value())
                .param("rootCause", record.rootCause())
                .param("workaround", record.workaround())
                .param("knownError", record.knownError())
                .param("fixChange", fixChange == null ? null : fixChange.value())
                .update();
    }

    @Override
    public Map<RequestKey, ProblemRecord> findKnownErrors(Set<ItServiceKey> hidden, SearchTerms search, int limit) {
        List<String> terms = search.terms();
        String matchesEveryTerm = IntStream.range(0, terms.size())
                .mapToObj(i -> " AND (" + matches("p.summary", i) + " OR " + matches("m.root_cause", i) + " OR "
                        + matches("m.workaround", i) + ")")
                .collect(Collectors.joining());
        JdbcClient.StatementSpec statement = jdbc.sql(SELECT
                        + " WHERE m.known_error AND NOT (pp.key = ANY (:hidden))" + matchesEveryTerm
                        + " ORDER BY p.created_at DESC, p.id DESC LIMIT :limit")
                .param("hidden", hidden.stream().map(ItServiceKey::value).toArray(String[]::new))
                .param("limit", limit);
        for (int i = 0; i < terms.size(); i++) {
            statement = statement.param("term" + i, "%" + escapeLike(terms.get(i)) + "%");
        }
        Map<RequestKey, ProblemRecord> found = new LinkedHashMap<>();
        statement
                .query((rs, row) -> Map.entry(problemKey(rs), record(rs, row)))
                .list()
                .forEach(entry -> found.put(entry.getKey(), entry.getValue()));
        return found;
    }

    private static String matches(String column, int term) {
        return "lower(normalize(" + column + ", NFKC)) LIKE :term" + term + " ESCAPE '\\'";
    }

    private static String escapeLike(String term) {
        return term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static RequestKey problemKey(ResultSet rs) throws SQLException {
        return new RequestKey(new ItServiceKey(rs.getString("problem_service")), rs.getInt("problem_number"));
    }

    private static ProblemRecord record(ResultSet rs, int row) throws SQLException {
        String changeItService = rs.getString("change_service");
        return new ProblemRecord(
                rs.getString("root_cause"),
                rs.getString("workaround"),
                rs.getBoolean("known_error"),
                changeItService == null
                        ? null
                        : new RequestKey(new ItServiceKey(changeItService), rs.getInt("change_number")));
    }
}
