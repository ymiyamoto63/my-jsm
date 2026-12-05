package com.example.backend.itsm.problem.application;

import com.example.backend.itsm.problem.domain.ProblemRecord;
import com.example.backend.platform.itservice.domain.ItServiceKey;
import com.example.backend.servicedesk.request.domain.RequestId;
import com.example.backend.servicedesk.request.domain.RequestKey;
import com.example.backend.shared.domain.SearchTerms;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public interface ProblemRecords {

    Optional<ProblemRecord> find(RequestId problem);

    void save(RequestId problem, ProblemRecord record, @Nullable RequestId fixChange);

    void delete(RequestId problem);

    Map<RequestKey, ProblemRecord> findKnownErrors(Set<ItServiceKey> hidden, SearchTerms search, int limit);
}
