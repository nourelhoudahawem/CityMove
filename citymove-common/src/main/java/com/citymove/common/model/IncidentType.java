package com.citymove.common.model;

/**
 * Types d'incidents pouvant affecter un bus ou une ligne.
 */
public enum IncidentType {
    RETARD,
    PANNE,
    SIGNAL_PERDU,
    AUTRE,
    REPRISE_SERVICE
}
