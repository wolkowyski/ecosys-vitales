package ar.edu.utn.frre.vitales.residents;

import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.security.Role;
import ar.edu.utn.frre.vitales.users.AppUser;

/**
 * RSW 1.2.2: a nurse only sees and edits the clinical information of the residents assigned to
 * them. The head nurse and the manager see every resident.
 */
@Component
public class ClinicalAccess {

    private final ResidentRepositories.Assignments assignments;
    private final ResidentRepositories.Residents residents;

    public ClinicalAccess(ResidentRepositories.Assignments assignments, ResidentRepositories.Residents residents) {
        this.assignments = assignments;
        this.residents = residents;
    }

    public boolean restrictedToAssigned(AppUser user) {
        return user.getRole() == Role.NURSE;
    }

    public Set<Long> assignedTo(AppUser user) {
        return assignments.findByNurseId(user.getId()).stream().map(NurseAssignment::getResidentId)
                .collect(Collectors.toSet());
    }

    /** The resident, or 404/403 if it does not exist or the nurse is not assigned to it. */
    public Resident require(AppUser user, Long residentId) {
        Resident resident = residents.findById(residentId).orElseThrow(() -> ApiException.notFound("Residente"));
        if (restrictedToAssigned(user) && !assignments.existsByNurseIdAndResidentId(user.getId(), residentId)) {
            throw ApiException.forbidden("Este residente no está asignado a vos");
        }
        return resident;
    }
}
