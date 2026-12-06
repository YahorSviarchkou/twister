package com.twister.domain.workshop;

import com.twister.domain.shared.DomainException;

/**
 * The workshop's details and print settings, kept once per installation. Until the owner saves them the workshop is
 * {@link #notSetUp()}: no details, documents on {@link PaperFormat#A4}.
 *
 * @param details {@code null} until the owner first saves them
 * @param version {@code 0} while nothing is stored; each save raises it by one
 */
public record Workshop(WorkshopDetails details, PaperFormat paperFormat, long version) {

    /** @throws DomainException {@code workshop.paperFormat.missing} without a paper format */
    public Workshop {
        if (paperFormat == null) {
            throw new DomainException("workshop.paperFormat.missing");
        }
    }

    /** What a new installation has before the owner fills anything in. */
    public static Workshop notSetUp() {
        return new Workshop(null, PaperFormat.A4, 0);
    }

    /** Whether the owner has saved the details, so documents can name the workshop. */
    public boolean isSetUp() {
        return details != null;
    }
}
