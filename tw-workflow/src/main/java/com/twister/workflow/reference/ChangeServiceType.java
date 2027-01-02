package com.twister.workflow.reference;

import com.twister.domain.shared.Money;

/**
 * The owner corrects a service of the price list. Every detail is replaced, by the same rules as
 * {@link AddServiceType}. A new price applies to work items added from now on; items already on orders keep theirs.
 *
 * @param version of the service the owner saw, see {@link ServiceTypeRow#version()}
 */
public record ChangeServiceType(long id, long version, String name, String description, Money price) {}
