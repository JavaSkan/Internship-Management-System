package Internship.Management.System.organization;

import Internship.Management.System.account.CompanyAdmin;
import Internship.Management.System.account.Student;
import Internship.Management.System.notification.INotificationManagement;
import Internship.Management.System.offer.InternshipOffer;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OneToOne;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
public class Company implements Organization {
    @Id
    private Long companyId;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_administrator_id", unique = true)
    private CompanyAdmin currentAdministrator;

    @ManyToMany
    @JoinTable(
            name = "company_followers",
            joinColumns = @JoinColumn(name = "company_id"),
            inverseJoinColumns = @JoinColumn(name = "student_id")
    )
    private Set<Student> followers = new HashSet<>();

    public Long getCompanyId() {
        return companyId;
    }

    public void setCompanyId(Long companyId) {
        this.companyId = companyId;
    }

    public void assignAdministrator(CompanyAdmin admin) {
        if (admin != null) {
            Company assignedCompany = admin.getCompany();
            if (assignedCompany != null && assignedCompany != this
                    && (companyId == null || !companyId.equals(assignedCompany.getCompanyId()))) {
                throw new IllegalArgumentException("The administrator already belongs to another company");
            }
        }
        var previous = currentAdministrator;
        currentAdministrator = admin;
        if (previous != null && !isAdmin(previous.getUserId())) {
            previous.synchronizeCompanyAssignment(null);
        }
        if (admin != null) {
            admin.synchronizeCompanyAssignment(this);
        }
    }

    public boolean isAdmin(UUID userId) {
        return currentAdministrator != null && currentAdministrator.getUserId().equals(userId);
    }

    public void addFollower(Student student) {
        followers.add(student);
    }

    public void removeFollower(Student student) {
        followers.remove(student);
    }

    public void notifyOfferPublished(InternshipOffer offer, INotificationManagement notifications) {
        for (Student student : followers) {
            student.onOfferPublished(offer, notifications);
        }
    }
}
