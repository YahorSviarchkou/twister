package com.twister.workflow.reference;

import com.twister.domain.reference.ServiceType;
import com.twister.domain.shared.Money;
import com.twister.workflow.shared.Prices;

/**
 * A line of the service price list.
 *
 * @param description {@code null} if not given
 * @param price {@code null} for a service stored without one
 * @param retired whether the workshop no longer offers it
 */
public record ServiceTypeRow(long id, String name, String description, Money price, boolean retired) {

    static ServiceTypeRow of(ServiceType serviceType) {
        return new ServiceTypeRow(
                serviceType.getId(),
                serviceType.getName(),
                serviceType.getDescription(),
                Prices.toMoney(serviceType.getPrice()),
                serviceType.isRetired());
    }
}
