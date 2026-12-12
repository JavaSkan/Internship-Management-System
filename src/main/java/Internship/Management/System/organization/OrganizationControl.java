package Internship.Management.System.organization;

import Internship.Management.System.account.Administrator;
import Internship.Management.System.account.AccountControl;
import Internship.Management.System.account.AccountRegistry;
import Internship.Management.System.account.User;
import Internship.Management.System.account.access.AccessLevel;
import Internship.Management.System.application.ApplicationControl;
import Internship.Management.System.offer.OfferControl;
import Internship.Management.System.internship.InternshipControl;
import Internship.Management.System.notification.NotificationControl;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.NoSuchElementException;

@Service
public class OrganizationControl {

    private final OrganizationDirectory organizationDirectory;
    private final AccountControl accountControl;
    private final AccountRegistry accountRegistry;
    private final ApplicationControl applicationControl;
    private final OfferControl offerControl;
    private final InternshipControl internshipControl;
    private final NotificationControl notificationControl;

    public OrganizationControl(
            OrganizationDirectory organizationDirectory,
            AccountControl accountControl,
            AccountRegistry accountRegistry,
            ApplicationControl applicationControl,
            OfferControl offerControl,
            InternshipControl internshipControl,
            NotificationControl notificationControl) {

        this.organizationDirectory = organizationDirectory;
        this.accountControl = accountControl;
        this.accountRegistry = accountRegistry;
        this.applicationControl = applicationControl;
        this.offerControl = offerControl;
        this.internshipControl = internshipControl;
        this.notificationControl = notificationControl;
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

        Organization organization = administrator.createOrganizationPage(data);

        return organizationDirectory.save(organization);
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

    private void authorizeOrganizationClosure(Organization organization) {
        if (internshipControl.hasOngoingInternships(organization)) {
            throw new IllegalStateException(
                    "Organization has ongoing internships.");
        }
    }

    private void deleteOrganizationDataAndLinks(Organization organization) {
        internshipControl.cancelFutureInternships(organization);
        offerControl.closeOffersAndRemoveReposts(organization);
        applicationControl.withdrawDepartingApplications(organization);
        applicationControl.detachRetainedReferences(organization);
    }

    private void eraseAccountsAndPersonalData(Organization organization) {
        Set<User> accounts = new LinkedHashSet<>();

        if (organization instanceof Company company) {
            accounts.addAll(company.getRecruiters());
        }

        if (organization instanceof University university) {
            accounts.addAll(university.getStudents());
            accounts.addAll(university.getPendingCandidates());
        }

        accounts.addAll(accountRegistry.findPendingMembers(organization));

        accounts.remove(organization.getAdministrator());
        accounts.add(organization.getAdministrator());

        for (User account : accounts) {
            accountControl.prepareAccountDeletion(account);
        }

        for (User account : accounts) {
            accountControl.deleteAccount(account);
        }
    }

    @Transactional
    public void deleteOrganization(
            Administrator administrator, AccessLevel access) {

        Organization organization = loadOwnPage(administrator, access);

        authorizeOrganizationClosure(organization);

        List<User> recipients = List.copyOf(
                notificationControl.getAffectedRecipients(organization));

        deleteOrganizationDataAndLinks(organization);
        eraseAccountsAndPersonalData(organization);

        organizationDirectory.delete(organization);

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        for (User recipient : recipients) {
                            notificationControl.notifyUser(
                                    recipient,
                                    "ORGANIZATION_CLOSED",
                                    "An organization associated with you has closed.");
                        }
                    }
                });
    }
}