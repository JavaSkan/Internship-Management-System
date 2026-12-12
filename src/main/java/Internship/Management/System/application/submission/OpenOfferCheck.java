package Internship.Management.System.application.submission;

import Internship.Management.System.application.ApplicationException;

import java.util.function.LongPredicate;

public final class OpenOfferCheck extends SubmissionCheck {
    private final LongPredicate open;

    public OpenOfferCheck(LongPredicate open, SubmissionCheck next) {
        super(next);
        this.open = open;
    }

    @Override
    protected void check(SubmissionRequest request) {
        if (!open.test(request.offerId())) {
            throw new ApplicationException(ApplicationException.Kind.CONFLICT, "This internship offer is no longer open.");
        }
    }
}
