package Internship.Management.System.organization;

import Internship.Management.System.account.Administrator;

public interface Organization {
    void updateDetails(OrganizationPageData changes);

    String getName();

    OrganizationPageData getPageData();

    Administrator getAdministrator();

    void assignAdministrator(Administrator administrator);
}