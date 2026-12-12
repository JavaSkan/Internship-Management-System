package Internship.Management.System.application.submission;

public abstract class SubmissionCheck {
    private final SubmissionCheck next;

    protected SubmissionCheck(SubmissionCheck next) {
        this.next = next;
    }

    public final void validate(SubmissionRequest request) {
        check(request);
        if (next != null) next.validate(request);
    }

    protected abstract void check(SubmissionRequest request);
}
