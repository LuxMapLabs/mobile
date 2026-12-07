package com.luxmap.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

private fun token(payload: String): String {
    val encoder = Base64.getUrlEncoder().withoutPadding()
    val header = encoder.encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
    return "$header.${encoder.encodeToString(payload.toByteArray())}.signature"
}

class JwtSubjectTest {
    @Test
    fun `reads the user id from the sub claim`() {
        assertEquals("USR-000042", jwtSubject(token("""{"sub":"USR-000042","role":"FieldEngineer"}""")))
    }

    @Test
    fun `reads a payload that needs url-safe characters`() {
        val sub = "Kỹ sư ~~~???>>>"
        assertEquals(sub, jwtSubject(token("""{"sub":"$sub"}""")))
    }

    @Test
    fun `a token without a sub claim gives no user id`() {
        assertNull(jwtSubject(token("""{"role":"FieldEngineer"}""")))
        assertNull(jwtSubject(token("""{"sub":""}""")))
        assertNull(jwtSubject(token("""{"sub":42}""")))
    }

    @Test
    fun `a malformed token gives no user id`() {
        assertNull(jwtSubject("not-a-jwt"))
        assertNull(jwtSubject("a.%%%.c"))
        assertNull(jwtSubject("a.${Base64.getUrlEncoder().encodeToString("not json".toByteArray())}.c"))
        assertNull(jwtSubject(""))
    }

    @Test
    fun `reads the role claim`() {
        assertEquals("manager", jwtRole(token("""{"sub":"USR-003","role":"manager"}""")))
        assertNull(jwtRole(token("""{"sub":"USR-003"}""")))
        assertNull(jwtRole("not-a-jwt"))
    }
}
