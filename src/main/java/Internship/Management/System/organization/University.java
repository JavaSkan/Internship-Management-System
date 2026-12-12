package Internship.Management.System.organization;

import Internship.Management.System.offer.InternshipOffer;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;

import java.util.HashSet;
import java.util.Set;

@Entity
public class University implements Organization {
    @Id
    private Long universityId;

    @ManyToMany
    @JoinTable(
            name = "university_offer_reposts",
            joinColumns = @JoinColumn(name = "university_id"),
            inverseJoinColumns = @JoinColumn(name = "offer_id")
    )
    private Set<InternshipOffer> repostedOffers = new HashSet<>();

    public Long getUniversityId() {
        return universityId;
    }

    public void setUniversityId(Long universityId) {
        this.universityId = universityId;
    }

    public void removeOfferLink(InternshipOffer offer) {
        repostedOffers.remove(offer);
    }

    public Set<InternshipOffer> getRepostedOffers() {
        return repostedOffers;
    }
}
