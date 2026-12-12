package Internship.Management.System.offer;

import Internship.Management.System.internship.InternshipType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record OfferView(
        Long offerId,
        String title,
        String description,
        String requirements,
        String location,
        InternshipType internshipType,
        LocalDate startDate,
        LocalDate endDate,
        LocalDateTime publishedAt,
        OfferStatus status,
        Long companyId,
        UUID assignedRecruiterId
) {
    public boolean isAvailable() {
        return status == OfferStatus.OPEN && companyId != null;
    }
}
