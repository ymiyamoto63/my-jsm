package com.example.backend.itsm.change.application;

import com.example.backend.itsm.change.domain.ChangeRecord;
import com.example.backend.itsm.change.domain.ChangeResult;
import com.example.backend.itsm.change.domain.ChangeReview;
import com.example.backend.servicedesk.request.domain.RequestId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface ChangeRecords {

    Optional<ChangeRecord> find(RequestId change);

    Map<RequestId, ChangeResult> findResults(List<RequestId> changes);

    void save(RequestId change, ChangeRecord record);

    void delete(RequestId change);

    void saveReview(RequestId change, ChangeReview review);
}
