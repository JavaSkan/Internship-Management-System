package Internship.Management.System.organization;

import Internship.Management.System.account.Administrator;
import Internship.Management.System.account.CompanyAdmin;
import Internship.Management.System.account.CompanyRecruiter;
import Internship.Management.System.account.Student;
import Internship.Management.System.offer.InternshipOffer;
import Internship.Management.System.offer.OfferObserver;
import Internship.Management.System.notification.INotificationManagement;

import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "company")
public class Company implements Organization {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "company_id")
    private Long companyId;

    @Column(name = "name")
    private String name;
    @Column(name = "description")
    private String description;
    @Column(name = "industry")
    private String industry;
    @Column(name = "address")
    private String address;
    @Column(name = "email")
    private String email;
    @Column(name = "phone_number")
    private String phoneNumber;
    @Column(name = "website")
    private String website;

    @OneToOne(optional = false)
    @JoinColumn(name = "administrator_id", nullable = false, unique = true)
    private CompanyAdmin administrator;

    @OneToMany(mappedBy = "company")
    private List<CompanyRecruiter> recruiters = new ArrayList<>();

    @OneToMany(mappedBy = "company")
    private List<InternshipOffer> offers = new ArrayList<>();

    @ManyToMany
    @JoinTable(
            name = "company_followers",
            joinColumns = @JoinColumn(name = "company_id"),
            inverseJoinColumns = @JoinColumn(name = "student_id"))
    private Set<Student> followers = new HashSet<>();

    protected Company() {
    }

    public Company(OrganizationPageData data) {
        updateDetails(data);
    }

    @Override
    public void updateDetails(OrganizationPageData changes) {
        this.name = changes.name();
        this.description = changes.description();
        this.industry = changes.industry();
        this.address = changes.address();
        this.email = changes.email();
        this.phoneNumber = changes.phoneNumber();
        this.website = changes.website();
    }

    public Long getCompanyId() {
        return companyId;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public OrganizationPageData getPageData() {
        return new OrganizationPageData(
                name, description, address,
                email, phoneNumber, website, industry);
    }

    @Override
    public CompanyAdmin getAdministrator() {
        return administrator;
    }

    public boolean isAdmin(UUID accountId) {
        return administrator != null && accountId.equals(administrator.getUserId());
    }

    void clearAdministratorForRemoval() {
        CompanyAdmin previous = administrator;
        administrator = null;
        if (previous != null) previous.synchronizeCompanyAssignment(null);
    }

    @Override
    public void assignAdministrator(Administrator administrator) {
        if (!(administrator instanceof CompanyAdmin companyAdmin)) {
            throw new IllegalArgumentException(
                    "Company administrator required.");
        }

        CompanyAdmin previous = this.administrator;
        this.administrator = companyAdmin;
        if (previous != null && previous != companyAdmin) previous.synchronizeCompanyAssignment(null);
        companyAdmin.synchronizeCompanyAssignment(this);
    }

    public List<CompanyRecruiter> getRecruiters() {
        return List.copyOf(recruiters);
    }

    public List<CompanyRecruiter> getVerifiedRecruiters() {
        return recruiters.stream()
                .filter(CompanyRecruiter::isActive)
                .toList();
    }

    public List<InternshipOffer> getOffers() {
        return List.copyOf(offers);
    }

    public void addFollower(Student student) {
        followers.add(student);
    }

    public void removeFollower(Student student) {
        followers.remove(student);
    }

    public void notifyOfferPublished(InternshipOffer offer, INotificationManagement notifications) {
        for (OfferObserver observer : followers) {
            observer.onOfferPublished(offer, notifications);
        }
    }
}
