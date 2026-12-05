package com.twister.domain;

import com.twister.domain.vehicle.Vehicle;
import java.util.List;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@SuperBuilder(toBuilder = true)
@NoArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class Customer extends AuditableModel {

    Long id;
    String surname;
    String name;
    String patronymic;
    String phone;
    String email;

    // TODO(discuss): rename to vehicles and move to the vehicle package when Customer drops Lombok; renaming a Lombok
    // member now would be a new violation of the frozen ArchUnit rule.
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    List<Vehicle> transportList;
}
