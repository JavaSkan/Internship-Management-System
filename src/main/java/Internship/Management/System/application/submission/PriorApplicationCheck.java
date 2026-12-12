package Internship.Management.System.application.submission;

import Internship.Management.System.application.ApplicationException;

import java.util.UUID;
import java.util.function.BiPredicate;

public final class PriorApplicationCheck extends SubmissionCheck {
    private final BiPredicate<UUID, Long> hasUnwithdrawnApplication;

    public PriorApplicationCheck(BiPredicate<UUID, Long> hasUnwithdrawnApplication, SubmissionCheck next) {
        super(next);
        this.hasUnwithdrawnApplication = hasUnwithdrawnApplication;
    }

    @Override
    protected void check(SubmissionRequest request) {
        if (hasUnwithdrawnApplication.test(request.student().id(), request.offerId())) {
            throw new ApplicationException(ApplicationException.Kind.CONFLICT,
                    "You already have an application for this offer that has not been withdrawn.");
        }
    }
}
