package ar.edu.utn.frre.vitales.common;

/** Regular expressions for the validation annotations. */
public final class Checks {

    /** For optional fields that cannot be left blank when they are sent. */
    public static final String HAS_TEXT = "(?s).*\\S.*";
    public static final String HAS_TEXT_MESSAGE = "no puede quedar vacío";

    private Checks() {
    }
}
