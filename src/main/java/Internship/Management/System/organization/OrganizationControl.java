package Internship.Management.System.organization;

import Internship.Management.System.account.Administrator;
import Internship.Management.System.account.AccountControl;
import Internship.Management.System.account.UserRepository;
import Internship.Management.System.account.User;
import Internship.Management.System.account.access.AccessLevel;
import Internship.Management.System.application.ApplicationControl;
import Internship.Management.System.offer.OfferControl;
import Internship.Management.System.internship.InternshipControl;
import Internship.Management.System.notification.INotificationManagement;
import Internship.Management.System.notification.NotificationEvent;
import Internship.Management.System.organization.succession.SuccessionRequestRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.NoSuchElementException;

@Service
public class OrganizationControl {

    private final OrganizationDirectory organizationDirectory;
    private final AccountControl accountControl;
    private final UserRepository users;
    private final ApplicationControl applicationControl;
    private final OfferControl offerControl;
    private final InternshipControl internshipControl;
    private final INotificationManagement notificationControl;
    private final SuccessionRequestRepository succession;

    public OrganizationControl(
            OrganizationDirectory organizationDirectory,
            AccountControl accountControl,
            UserRepository users,
            ApplicationControl applicationControl,
            OfferControl offerControl,
            InternshipControl internshipControl,
            INotificationManagement notificationControl,
            SuccessionRequestRepository succession) {

        this.organizationDirectory = organizationDirectory;
        this.accountControl = accountControl;
        this.users = users;
        this.applicationControl = applicationControl;
        this.offerControl = offerControl;
        this.internshipControl = internshipControl;
        this.notificationControl = notificationControl;
        this.succession = succession;
    }

    private void validateData(OrganizationPageData data) {
        if (data == null || data.name() == null || data.name().isBlank()) {
            throw new IllegalArgumentException("Organization name is required.");
        }
    }

    @Transactional
    public Organization createOrganization(
            Administrator administrator,
            OrganizationPageData data,
            AccessLevel access) {

        if (administrator == null ||
                access != AccessLevel.ORGANIZATION_CREATION ||
                organizationDirectory.findOwnedOrganization(administrator).isPresent()) {

            throw new IllegalArgumentException(
                    "Organization creation is not allowed.");
        }

        validateData(data);

        if (organizationDirectory.organizationExists(data.name())) {
            throw new IllegalArgumentException(
                    "Organization name is already in use.");
        }

        Administrator incumbent = (Administrator) users.findById(administrator.getUserId()).orElseThrow();
        Organization organization = incumbent.createOrganizationPage(new Internship.Management.System.account.OrganizationPageData(
                data.name(), data.description(), data.industry(), data.address(), data.email(), data.phoneNumber(), data.website()));
        Organization saved = organizationDirectory.save(organization);
        incumbent.completeOrganizationCreation(saved);
        return saved;
    }

    public Organization loadOwnPage(
            Administrator administrator, AccessLevel access) {

        if (administrator == null ||
                access != AccessLevel.ADMINISTRATION) {
            throw new SecurityException("Administration access required.");
        }

        return organizationDirectory.findOwnedOrganization(administrator)
                .orElseThrow(() ->
                        new NoSuchElementException("Organization not found."));
    }

    @Transactional
    public Organization editOrganizationPage(
            Administrator administrator,
            OrganizationPageData changes,
            AccessLevel access) {

        Organization organization = loadOwnPage(administrator, access);

        validateData(changes);

        if (!changes.name().equalsIgnoreCase(organization.getName()) &&
                organizationDirectory.organizationExists(changes.name())) {

            throw new IllegalArgumentException(
                    "Organization name is already in use.");
        }

        organization.updateDetails(changes);

        return organizationDirectory.save(organization);
    }

    @Transactional
    public boolean deleteOrganization(Administrator administrator, AccessLevel access) {
        accountControl.requireErasureAvailable();
        Organization organization = loadOwnPage(administrator, access);
        List<Long> companyOfferIds = organization instanceof Company company
                ? company.getOffers().stream().map(offer -> offer.getOfferId()).toList() : List.of();
        boolean ongoing = organization instanceof University university
                ? internshipControl.hasOngoingInternshipsForUniversity(university.getUniversityId())
                : internshipControl.hasOngoingInternshipsForOffers(companyOfferIds);
        if (ongoing) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
                "Resolve ongoing internships before closing this organization.");

        Set<User> members = new LinkedHashSet<>();
        if (organization instanceof Company company) {
            members.addAll(company.getRecruiters());
        } else if (organization instanceof University university) {
            members.addAll(university.getStudents());
            members.addAll(university.getUnassignedCandidates());
            internshipControl.cancelFutureInternshipsForUniversityClosure(university.getUniversityId());
        }
        members.remove(organization.getAdministrator());
        boolean waitingForFiles = false;
        for (User member : members) {
            if (accountControl.prepareAccountDeletion(member, false)) accountControl.deleteAccount(member);
            else waitingForFiles = true;
        }
        if (waitingForFiles) return false;

        Set<UUID> recipients = new LinkedHashSet<>();
        if (organization instanceof Company company) {
            internshipControl.cancelFutureInternshipsForCompanyClosure(companyOfferIds);
            recipients.addAll(offerControl.removeCompanyOffers(company.getCompanyId()));
        } else if (organization instanceof University university) {
            for (long offerId : applicationControl.universityOfferIds(university.getUniversityId())) {
                offerControl.find(offerId).map(offer -> offer.recruiterId()).ifPresent(recipients::add);
            }
            offerControl.removeUniversityReposts(university.getUniversityId());
            applicationControl.detachClosedUniversity(university.getUniversityId());
            succession.deleteAllByUniversityId(university.getUniversityId());
        }

        Administrator incumbent = organization.getAdministrator();
        organizationDirectory.delete(organization);
        accountControl.prepareAccountDeletion(incumbent, false);
        accountControl.deleteAccount(incumbent);
        recipients.remove(incumbent.getUserId());
        members.forEach(member -> recipients.remove(member.getUserId()));
        for (User recipient : users.findAllById(recipients)) {
            if (recipient.isActive()) notificationControl.notifyUser(recipient, NotificationEvent.ORGANIZATION_CLOSED, null);
        }
        return true;
    }
}
