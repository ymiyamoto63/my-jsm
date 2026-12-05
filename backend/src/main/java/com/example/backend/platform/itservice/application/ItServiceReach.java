package com.example.backend.platform.itservice.application;

import com.example.backend.platform.identity.domain.Role;
import com.example.backend.platform.identity.domain.User;
import com.example.backend.platform.itservice.domain.CustomerReach;
import com.example.backend.platform.itservice.domain.ItService;
import com.example.backend.platform.itservice.domain.ItServiceKey;
import com.example.backend.platform.itservice.domain.RequestTypeId;
import com.example.backend.platform.organization.application.CustomerCompanies;
import com.example.backend.platform.organization.application.Organizations;
import com.example.backend.platform.organization.domain.CustomerCompanyId;
import com.example.backend.platform.organization.domain.Organization;
import com.example.backend.platform.organization.domain.OrganizationId;
import com.example.backend.platform.organization.domain.SharingTarget;
import com.example.backend.shared.application.MailGatewayOnly;
import com.example.backend.shared.application.SignedIn;
import com.example.backend.shared.application.StaffOnly;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@SignedIn
public class ItServiceReach {

    private final ItServices itServices;
    private final PortalAudiences audiences;
    private final AgentScope scope;
    private final Organizations organizations;
    private final CustomerCompanies companies;
    private final ItServiceAdministration administration;
    private final ItServiceHandlers handlers;

    public ItServiceReach(
            ItServices itServices,
            PortalAudiences audiences,
            AgentScope scope,
            Organizations organizations,
            CustomerCompanies companies,
            ItServiceAdministration administration,
            ItServiceHandlers handlers) {
        this.itServices = itServices;
        this.audiences = audiences;
        this.scope = scope;
        this.organizations = organizations;
        this.companies = companies;
        this.administration = administration;
        this.handlers = handlers;
    }

    @Transactional(readOnly = true)
    public List<SharingTarget> sharableBy(User viewer, ItServiceKey key) {
        ItService itService = administration.getItServiceFor(viewer, key);
        List<SharingTarget> targets = new ArrayList<>();
        organizations.findByMember(viewer.id()).stream()
                .filter(organization -> audiences.admitsOrganization(itService.id(), organization.id()))
                .map(SharingTarget::of)
                .forEach(targets::add);
        companies.findByMember(viewer.id()).stream()
                .filter(company -> company.organizations().size() > 1)
                .filter(company -> audiences.admitsCompany(itService.id(), company.id()))
                .map(SharingTarget::of)
                .forEach(targets::add);
        return targets;
    }

    @Transactional(readOnly = true)
    public Optional<SharingTarget> sharable(User viewer, ItServiceKey key, UUID target) {
        return sharableBy(viewer, key).stream()
                .filter(candidate -> candidate.id().equals(target))
                .findFirst();
    }

    @StaffOnly
    @Transactional(readOnly = true)
    public CustomerReach customersOf(User staff) {
        return staff.role() == Role.AGENT ? audiences.reachOf(handlers.handledBy(staff.id())) : CustomerReach.EVERYONE;
    }

    @StaffOnly
    @Transactional(readOnly = true)
    public List<Organization> organizationsOf(User staff) {
        CustomerReach reach = customersOf(staff);
        return organizations.findAll().stream()
                .filter(organization -> reach.reachesOrganization(organization.id()))
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean admits(User user, ItServiceKey key) {
        return user.role().isStaff() ? scope.handles(user, key) : admitsCustomer(user, key);
    }

    @Transactional(readOnly = true)
    public boolean mayApprove(User user, ItServiceKey key) {
        return user.role().isStaff() ? handlers.approvesFor(user.id(), key) : admitsCustomer(user, key);
    }

    @MailGatewayOnly
    @Transactional(readOnly = true)
    public boolean admitsMailFrom(@Nullable User sender, ItService itService, RequestTypeId type) {
        if (sender == null) {
            return itServices.openToEveryone().contains(itService.id());
        }
        return sender.role().isStaff()
                ? scope.handlesMailFrom(sender, itService.key())
                : admitsCustomer(sender, itService.key())
                        && !audiences.withheldFrom(sender.id(), itService.id()).contains(type);
    }

    @StaffOnly
    @Transactional(readOnly = true)
    public boolean admitsRequestFrom(User reporter, ItService itService, RequestTypeId type) {
        return reporter.role().isStaff()
                || (admitsCustomer(reporter, itService.key())
                        && !audiences
                                .withheldFrom(reporter.id(), itService.id())
                                .contains(type));
    }

    @StaffOnly
    @Transactional(readOnly = true)
    public boolean admitsSharing(ItService itService, SharingTarget target) {
        return switch (target.kind()) {
            case ORGANIZATION -> audiences.admitsOrganization(itService.id(), new OrganizationId(target.id()));
            case COMPANY -> audiences.admitsCompany(itService.id(), new CustomerCompanyId(target.id()));
        };
    }

    private boolean admitsCustomer(User customer, ItServiceKey key) {
        return itServices
                .findByKey(key)
                .filter(itService -> audiences.admitting(customer.id()).contains(itService.id()))
                .isPresent();
    }
}
