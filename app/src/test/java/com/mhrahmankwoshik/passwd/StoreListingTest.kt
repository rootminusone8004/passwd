package com.mhrahmankwoshik.passwd

import com.mhrahmankwoshik.passwd.pass.StoreListing
import org.junit.Assert.assertEquals
import org.junit.Test

class StoreListingTest {

    @Test
    fun `parses find output into sorted entry names`() {
        val out = "./social/twitter.gpg\n./Email/gmail.gpg\n./bank.gpg\n./.gpg-id\n./.git/x.gpg\n\n"
        assertEquals(listOf("bank", "Email/gmail", "social/twitter"), StoreListing.parse(out))
    }

    @Test
    fun `filter matches every word anywhere in the path`() {
        val entries = listOf("Email/gmail", "Email/work", "social/twitter")
        assertEquals(listOf("Email/gmail"), StoreListing.filter(entries, "mail gm"))
        assertEquals(entries, StoreListing.filter(entries, "  "))
        assertEquals(listOf("social/twitter"), StoreListing.filter(entries, "TWIT"))
    }

    @Test
    fun `name and folder`() {
        assertEquals("gmail", StoreListing.name("Email/personal/gmail"))
        assertEquals("Email/personal", StoreListing.folder("Email/personal/gmail"))
        assertEquals("", StoreListing.folder("bank"))
    }
}
