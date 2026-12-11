package Internship.Management.System.offer;

import java.util.List;
import java.util.UUID;

public record OfferReassignmentOptions(List<OfferView> offers, List<UUID> recruiterIds) {
}
