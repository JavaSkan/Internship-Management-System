package Internship.Management.System.offer;

import java.util.List;

public record OfferBrowsePage(List<Item> offers, boolean hasNext) {
    public record Item(Long id, String title, String companyName, String location, OfferStatus status, boolean canApply) { }
}
