package com.example.backend.servicedesk.stafffield.application;

import com.example.backend.platform.itservice.domain.ItServiceId;
import com.example.backend.servicedesk.request.domain.RequestId;
import com.example.backend.servicedesk.stafffield.domain.StaffAnswer;
import com.example.backend.servicedesk.stafffield.domain.StaffField;
import com.example.backend.servicedesk.stafffield.domain.StaffFieldDraft;
import com.example.backend.servicedesk.stafffield.domain.StaffFieldId;
import java.util.List;

public interface StaffFields {

    List<StaffField> findByItService(ItServiceId itService);

    void replace(ItServiceId itService, List<StaffFieldDraft> fields);

    List<StaffAnswer> answers(ItServiceId itService, RequestId request);

    void answer(RequestId request, StaffFieldId field, String value);

    void forget(RequestId request);
}
