package com.example.backend.servicedesk.requestmove.domain;

import com.example.backend.servicedesk.request.domain.ServiceRequest;

public record RequestMoved(ServiceRequest before, ServiceRequest after) {}
