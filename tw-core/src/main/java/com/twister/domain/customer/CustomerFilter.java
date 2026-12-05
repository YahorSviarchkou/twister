package com.twister.domain.customer;

/**
 * What a customer search asks storage for; {@code null} or blank fields do not filter, so an empty filter matches
 * everybody.
 *
 * @param name words that each occur in the surname, name or patronymic, ignoring case
 * @param phoneDigits digits that occur in the stored phone, which keeps only digits and a leading {@code +}
 */
public record CustomerFilter(String name, String phoneDigits) {}
