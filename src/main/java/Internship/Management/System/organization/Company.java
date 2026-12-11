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

@Entity
public class Company {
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
        currentAdministrator = admin;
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
