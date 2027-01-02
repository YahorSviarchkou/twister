package com.twister.domain.workshop;

import com.twister.domain.shared.DomainException;

/**
 * What the workshop prints about itself on its documents. Every text is stripped of surrounding blanks; an optional
 * one left blank is {@code null}. Lengths count characters, so that a name in Cyrillic gets as much room as one in
 * Latin letters.
 *
 * @param name required
 * @param phone as the workshop wants it printed, not normalised like a customer's phone
 * @param taxId the registration or tax number of the business, in whatever form the country uses
 * @param intakeTerms the conditions the customer accepts when leaving a vehicle, printed on the intake receipt; may
 *     span several lines
 * @param warranty what the workshop guarantees for its work, printed on the work receipt; may span several lines
 */
public record WorkshopDetails(
        String name,
        String address,
        String phone,
        String email,
        String website,
        String taxId,
        String intakeTerms,
        String warranty) {

    public static final int NAME_MAX = 120;
    public static final int ADDRESS_MAX = 250;
    public static final int PHONE_MAX = 40;
    public static final int EMAIL_MAX = 120;
    public static final int WEBSITE_MAX = 120;
    public static final int TAX_ID_MAX = 32;
    public static final int INTAKE_TERMS_MAX = 4_000;
    public static final int WARRANTY_MAX = 4_000;

    /**
     * @throws DomainException {@code workshop.name.missing} without a name, {@code workshop.<field>.tooLong} for a text
     *     over its limit
     */
    public WorkshopDetails {
        name = clean(name, "name", NAME_MAX);
        if (name == null) {
            throw new DomainException("workshop.name.missing");
        }
        address = clean(address, "address", ADDRESS_MAX);
        phone = clean(phone, "phone", PHONE_MAX);
        email = clean(email, "email", EMAIL_MAX);
        website = clean(website, "website", WEBSITE_MAX);
        taxId = clean(taxId, "taxId", TAX_ID_MAX);
        intakeTerms = clean(intakeTerms, "intakeTerms", INTAKE_TERMS_MAX);
        warranty = clean(warranty, "warranty", WARRANTY_MAX);
    }

    private static String clean(String text, String field, int max) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String stripped = text.strip();
        if (stripped.codePointCount(0, stripped.length()) > max) {
            throw new DomainException("workshop." + field + ".tooLong", max);
        }
        return stripped;
    }
}
