package Internship.Management.System.internship;

import Internship.Management.System.account.profile.CurrentAccount.Actor;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class InternshipControl implements IInternshipManagement {
    private final InternshipRepository repository;

    public InternshipControl(InternshipRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Internship createFromApprovedApplication(ApprovedApplication application) {
        Objects.requireNonNull(application.studentId(), "studentId");
        Objects.requireNonNull(application.assignedRecruiterId(), "assignedRecruiterId");
        validateDates(application.reservedStart(), application.reservedEnd());
        repository.insertIfAbsent(application);
        return repository.findByApplicationId(application.applicationId()).orElseThrow();
    }

    @Override
    public boolean hasDateConflict(UUID studentId, LocalDate startDate, LocalDate endDate) {
        validateDates(startDate, endDate);
        return repository.existsByStudentIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                studentId, InternshipStatus.CONFIRMED, endDate, startDate);
    }

    public List<Internship> list(Actor actor) {
        return switch (actor.role()) {
            case STUDENT -> repository.findByStudentIdOrderByStartDateDesc(actor.userId());
            case COMPANY_ADMIN -> repository.findByCompanyIdOrderByStartDateDesc(actor.organizationId());
            case UNIVERSITY_ADMIN -> repository.findByUniversityIdOrderByStartDateDesc(actor.organizationId());
            case COMPANY_RECRUITER -> repository.findByCompanyIdAndAssignedRecruiterIdOrderByStartDateDesc(
                    actor.organizationId(), actor.userId());
        };
    }
    /*when u select an internship */
    public Internship details(Actor actor, long internshipId) {
        return repository.findById(internshipId).filter(internship -> canView(actor, internship))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private boolean canView(Actor actor, Internship internship) {
        return switch (actor.role()) {
            case STUDENT -> actor.userId().equals(internship.getStudentId());
            case COMPANY_ADMIN -> Objects.equals(actor.organizationId(), internship.getCompanyId());
            case UNIVERSITY_ADMIN -> Objects.equals(actor.organizationId(), internship.getUniversityId());
            case COMPANY_RECRUITER -> Objects.equals(actor.organizationId(), internship.getCompanyId())
                    && actor.userId().equals(internship.getAssignedRecruiterId());
        };
    }

    private void validateDates(LocalDate start, LocalDate end) {
        if (start == null || end == null || !start.isBefore(end)) {
            throw new IllegalArgumentException("The reserved start date must precede the end date");
        }
    }
}
