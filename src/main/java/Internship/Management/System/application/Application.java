package Internship.Management.System.application;

import Internship.Management.System.offer.InternshipOffer;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Entity
public class Application {
    @Id
    private Long applicationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "offer_id", nullable = false)
    private InternshipOffer offer;

    public Long getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(Long applicationId) {
        this.applicationId = applicationId;
    }

    public InternshipOffer getOffer() {
        return offer;
    }

    public void setOffer(InternshipOffer offer) {
        this.offer = offer;
    }
}
