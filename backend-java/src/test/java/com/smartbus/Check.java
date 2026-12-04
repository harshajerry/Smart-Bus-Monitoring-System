package com.smartbus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartbus.error.ApiException;
import org.junit.jupiter.api.function.Executable;

/** Small helpers shared by the tests. */
final class Check {
    private Check() { }

    /** The code must fail with this HTTP status. */
    static void status(int expected, Executable code) {
        ApiException e = assertThrows(ApiException.class, code);
        assertEquals(expected, e.getStatus());
    }
}
