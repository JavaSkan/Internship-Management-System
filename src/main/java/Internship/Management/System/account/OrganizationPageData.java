package Internship.Management.System.account;

/** Factory input chosen for the UML's untyped data argument; not an organization entity. */
public record OrganizationPageData(String name, String description, String industry, String address,
                                   String email, String phoneNumber, String website) {
    public Internship.Management.System.organization.OrganizationPageData organizationData() {
        return new Internship.Management.System.organization.OrganizationPageData(name, description, address, email,
                phoneNumber, website, industry);
    }
}
