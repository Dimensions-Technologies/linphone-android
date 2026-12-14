package org.linphone.models.contact

import io.reactivex.rxjava3.subjects.BehaviorSubject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.linphone.models.realtime.ContactMatch

class ContactDirectoryRulesTest {

    private val personal = directory(
        name = "Personal",
        roles = mapOf("user-1" to ContactDirectoryRules.CONTRIBUTOR_ROLE)
    )

    private fun directory(
        name: String = "Personal",
        roles: Map<String, String> = emptyMap(),
        fields: List<FieldDefinitionModel> = standardFields()
    ) = ContactDirectoryModel(
        id = "dir-$name",
        tenantId = "tenant-1",
        name = name,
        fields = fields,
        userRoleAssociations = roles
    )

    private fun standardFields() = listOf(
        FieldDefinitionModel("id", "Id", "", DirectoryFieldTypes.ID),
        FieldDefinitionModel("fullName", "Full Name", "", DirectoryFieldTypes.CONTACT_NAME),
        FieldDefinitionModel("phone1", "Phone number", "", DirectoryFieldTypes.PHONE),
        FieldDefinitionModel("title", "Title", "", DirectoryFieldTypes.TEXT),
        FieldDefinitionModel("companyName", "Company Name", "", DirectoryFieldTypes.COMPANY_NAME),
        FieldDefinitionModel("email", "Email address", "", DirectoryFieldTypes.EMAIL),
        FieldDefinitionModel("phone2", "Phone 2", "", DirectoryFieldTypes.PHONE),
        FieldDefinitionModel("avatar", "Avatar", "", DirectoryFieldTypes.AVATAR),
        FieldDefinitionModel("blf", "BLF", "", DirectoryFieldTypes.BLF)
    )

    @Test
    fun `finds the Personal directory by name`() {
        val other = directory(name = "Suppliers")
        assertEquals(personal, ContactDirectoryRules.findPersonalDirectory(listOf(other, personal)))
        assertNull(ContactDirectoryRules.findPersonalDirectory(listOf(other)))
    }

    @Test
    fun `other listed directories leave out Personal, user, personal-type and HubSpot directories`() {
        val shared = directory(name = "Suppliers").copy(type = "TenantContactDirectory")
        val userDirectory = directory(name = "Users").copy(type = "UserContactDirectory")
        val otherPersonal = directory(name = "Someone's").copy(type = "PersonalContactDirectory")
        val hubspot = directory(name = "HubSpot").copy(type = "HubspotContactDirectory")
        val personalTyped = personal.copy(type = "PersonalContactDirectory")

        val listed = ContactDirectoryRules.otherListedDirectories(
            listOf(personalTyped, shared, userDirectory, otherPersonal, hubspot)
        )

        assertEquals(listOf(shared), listed)
        assertEquals(
            personalTyped,
            ContactDirectoryRules.findPersonalDirectory(listOf(hubspot, personalTyped))
        )
    }

    @Test
    fun `numbers are matched against every directory but HubSpot, listed or not`() {
        val shared = directory(name = "Suppliers").copy(type = "TenantContactDirectory")
        val userDirectory = directory(name = "Users").copy(type = "UserContactDirectory")
        val otherPersonal = directory(name = "Someone's").copy(type = "PersonalContactDirectory")
        val hubspot = directory(name = "HubSpot").copy(type = "HubspotContactDirectory")

        assertEquals(
            listOf(shared, userDirectory, otherPersonal, personal),
            ContactDirectoryRules.matchedDirectories(
                listOf(shared, userDirectory, hubspot, otherPersonal, personal)
            )
        )
    }

    @Test
    fun `contributor role for the user or for everyone allows editing`() {
        assertTrue(ContactDirectoryRules.canContribute(personal, "user-1"))
        assertFalse(ContactDirectoryRules.canContribute(personal, "user-2"))
        assertFalse(ContactDirectoryRules.canContribute(personal, null))

        val everyone = directory(roles = mapOf("*" to ContactDirectoryRules.CONTRIBUTOR_ROLE))
        assertTrue(ContactDirectoryRules.canContribute(everyone, "user-2"))

        val readOnly = directory(roles = mapOf("user-1" to "customer.directories.reader"))
        assertFalse(ContactDirectoryRules.canContribute(readOnly, "user-1"))
    }

    @Test
    fun `missing role associations from the gateway mean no editing`() {
        val json = """{"id":"d1","name":"Personal"}"""
        val parsed = org.linphone.utils.GsonUtils.create().fromJson(
            json,
            ContactDirectoryModel::class.java
        )
        assertFalse(ContactDirectoryRules.canContribute(parsed, "user-1"))
    }

    @Test
    fun `additional fields leave out name, primary phone, avatar, id and BLF`() {
        val ids = ContactDirectoryRules.additionalFields(personal).map { it.id }
        assertEquals(listOf("title", "companyName", "email", "phone2"), ids)
    }

    @Test
    fun `name or company is required when the directory has both`() {
        assertFalse(ContactDirectoryRules.isNameOrCompanyValid(personal, mapOf("fullName" to "  ")))
        assertTrue(
            ContactDirectoryRules.isNameOrCompanyValid(personal, mapOf("fullName" to "Chris"))
        )
        assertTrue(
            ContactDirectoryRules.isNameOrCompanyValid(personal, mapOf("companyName" to "Xarios"))
        )
    }

    @Test
    fun `name is required when the directory has no company field`() {
        val noCompany = directory(fields = standardFields().filter { it.id != "companyName" })
        assertFalse(
            ContactDirectoryRules.isNameOrCompanyValid(noCompany, mapOf("companyName" to "Xarios"))
        )
        assertTrue(
            ContactDirectoryRules.isNameOrCompanyValid(noCompany, mapOf("fullName" to "Chris"))
        )
    }

    @Test
    fun `primary phone is required`() {
        assertFalse(ContactDirectoryRules.isPrimaryPhoneValid(personal, mapOf("phone1" to " ")))
        assertTrue(ContactDirectoryRules.isPrimaryPhoneValid(personal, mapOf("phone1" to "1024")))
    }

    @Test
    fun `request drops empty fields and converts external numbers to E164`() {
        val request = ContactDirectoryRules.buildRequest(
            personal,
            "",
            mapOf(
                "fullName" to " Chris Rawlinson ",
                "phone1" to "07968 543537",
                "phone2" to "(0161) 496-0000",
                "email" to "",
                "title" to "Mr"
            ),
            isInternalNumber = false,
            countryCode = "GB"
        )

        assertEquals("IContactItem", request.dtype)
        assertEquals("ContactItem", request.type)
        assertEquals("", request.id)
        assertEquals("tenant-1", request.tenantId)
        assertEquals("dir-Personal", request.directoryId)
        assertEquals(
            mapOf(
                "fullName" to "Chris Rawlinson",
                "phone1" to "+447968543537",
                "phone2" to "+441614960000",
                "title" to "Mr"
            ),
            request.fields.associate { it.id to it.value }
        )
    }

    @Test
    fun `internal numbers are kept as dialled and set the BLF field`() {
        val request = ContactDirectoryRules.buildRequest(
            personal,
            "contact-1",
            mapOf("fullName" to "Chris", "phone1" to "10 24", "blf" to "true"),
            isInternalNumber = true,
            countryCode = "GB"
        )

        assertEquals("contact-1", request.id)
        assertEquals(
            mapOf("fullName" to "Chris", "phone1" to "1024", "blf" to "true"),
            request.fields.associate { it.id to it.value }
        )
    }

    @Test
    fun `turning internal number off removes the BLF field`() {
        val request = ContactDirectoryRules.buildRequest(
            personal,
            "contact-1",
            mapOf("fullName" to "Chris", "phone1" to "01614960000", "blf" to "true"),
            isInternalNumber = false,
            countryCode = "GB"
        )

        assertFalse(request.fields.any { it.id == "blf" })
    }

    @Test
    fun `E164 keeps feature codes, short numbers and unparseable input`() {
        assertEquals("*72", ContactDirectoryRules.toE164("*72", "GB"))
        assertEquals("1024", ContactDirectoryRules.toE164("1024", "GB"))
        assertEquals("+14155550100", ContactDirectoryRules.toE164("+14155550100", "GB"))
        assertEquals("12345", ContactDirectoryRules.toE164("12345", "ZZ"))
    }

    @Test
    fun `internal number is read from the BLF field`() {
        val contact = ContactItemModel("c1", "dir-Personal", listOf(FieldItemModel("blf", "true")))
        assertTrue(ContactDirectoryRules.isInternalNumber(personal, contact))
        assertFalse(
            ContactDirectoryRules.isInternalNumber(personal, ContactItemModel("c2", "dir-Personal"))
        )
    }

    @Test
    fun `primary number is the first phone field with a value`() {
        val contact = ContactItemModel(
            "c1",
            "dir-Personal",
            listOf(
                FieldItemModel("phone1", " "),
                FieldItemModel("phone3", "1024"),
                FieldItemModel("phone2", "2048")
            )
        )
        assertEquals("2048", ContactDirectoryRules.primaryPhoneNumber(contact))
        assertNull(ContactDirectoryRules.primaryPhoneNumber(ContactItemModel("c2", "dir-Personal")))
    }

    @Test
    fun `secondary field is the first later display field with a value other than the number`() {
        val directory = personal.copy(
            displayFields = listOf("fullName", "phone1", "email", "companyName")
        )
        val contact = ContactItemModel(
            "c1",
            "dir-Personal",
            listOf(
                FieldItemModel("fullName", "Chris"),
                FieldItemModel("phone1", "1024"),
                FieldItemModel("email", ""),
                FieldItemModel("companyName", "Xarios")
            )
        )

        assertEquals(
            "companyName",
            ContactDirectoryRules.secondaryDisplayField(directory, contact)?.id
        )
        assertNull(
            ContactDirectoryRules.secondaryDisplayField(
                directory,
                ContactItemModel(
                    "c2",
                    "dir-Personal",
                    listOf(FieldItemModel("fullName", "Chris"), FieldItemModel("phone1", "1024"))
                )
            )
        )
    }

    @Test
    fun `line status is watched for favourite internal contacts in contributor directories`() {
        fun contact(id: String, phone: String, blf: Boolean) = ContactItemModel(
            id,
            "dir-Personal",
            listOfNotNull(
                FieldItemModel("phone1", phone),
                if (blf) FieldItemModel("blf", "true") else null
            )
        )
        val readOnly = directory(name = "Shared")

        val subscriptions = ContactDirectoryRules.blfSubscriptions(
            listOf(
                personal to listOf(
                    contact("fav-internal", "1024", true),
                    contact("fav-external", "+447968543537", true),
                    contact("fav-not-internal", "2048", false),
                    contact("not-fav", "3072", true)
                ),
                readOnly to listOf(contact("read-only", "4096", true))
            ),
            favouriteContactIds = setOf(
                "fav-internal",
                "fav-external",
                "fav-not-internal",
                "read-only"
            ),
            userId = "user-1"
        )

        assertEquals(mapOf("fav-internal" to "1024"), subscriptions)
    }

    @Test
    fun `call history numbers match contacts in E164 form`() {
        val mobile = ContactItemModel(
            "c1",
            "dir-Personal",
            listOf(FieldItemModel("phone2", "07921 910119"))
        )
        val extension = ContactItemModel(
            "c2",
            "dir-Personal",
            listOf(FieldItemModel("phone1", "1024"))
        )
        val notAPhoneField = ContactItemModel(
            "c3",
            "dir-Personal",
            listOf(FieldItemModel("title", "+441614960000"))
        )
        val directories = listOf(personal to listOf(notAPhoneField, mobile, extension))

        assertEquals(
            mobile,
            ContactDirectoryRules.findContactByPhone(directories, "+447921910119", "GB")
        )
        assertEquals(extension, ContactDirectoryRules.findContactByPhone(directories, "1024", "GB"))
        assertNull(ContactDirectoryRules.findContactByPhone(directories, "+441614960000", "GB"))
        assertNull(ContactDirectoryRules.findContactByPhone(directories, "", "GB"))
    }

    @Test
    fun `a name or other text with no digits matches no contact`() {
        val noNumber = ContactItemModel(
            "c1",
            "dir-Personal",
            listOf(FieldItemModel("fullName", "ACC Voice & Data Networks"), FieldItemModel("phone1", "N/A"))
        )
        val emptyNumber = ContactItemModel(
            "c2",
            "dir-Personal",
            listOf(FieldItemModel("phone1", ""))
        )
        val directories = listOf(personal to listOf(noNumber, emptyNumber))

        assertNull(ContactDirectoryRules.findContactByPhone(directories, "Noel Test", "GB"))
        assertNull(ContactDirectoryRules.findContactByPhone(directories, "N/A", "GB"))
        assertNull(ContactDirectoryRules.findContactByPhone(directories, "*#", "GB"))
    }

    @Test
    fun `a name with digits in it isn't reduced to a number`() {
        // A parked caller's BLF display is their name, e.g. "Draper 2"
        val two = ContactItemModel(
            "c1",
            "dir-Personal",
            listOf(FieldItemModel("fullName", "Fullname"), FieldItemModel("phone1", "Ext 2"))
        )
        val draper = ContactItemModel(
            "c2",
            "dir-Users",
            listOf(FieldItemModel("fullName", "Draper 2"), FieldItemModel("phone1", "1041"))
        )
        val users = directory(name = "Users").copy(type = "UserContactDirectory")
        val directories = listOf(personal to listOf(two), users to listOf(draper))

        assertNull(ContactDirectoryRules.findContactByPhone(directories, "Draper 2", "GB"))
        assertNull(ContactDirectoryRules.findContactByPhone(directories, "2", "GB"))
        assertEquals(draper, ContactDirectoryRules.findContactByPhone(directories, "1041", "GB"))
        assertEquals(
            "Draper 2",
            ContactDirectoryRules.findContactAndDirectoryByPhone(directories, "1041", "GB")
                ?.let { (directory, contact) -> ContactDirectoryRules.toContactMatch(directory, contact).displayName }
        )
    }

    @Test
    fun `formatting is ignored when matching numbers`() {
        assertEquals("07921910119", ContactDirectoryRules.toMatchable("07921 910-119"))
        assertEquals("+441614960000", ContactDirectoryRules.toMatchable("+44 (161) 496.0000"))
        assertEquals("*3101", ContactDirectoryRules.toMatchable("*3101"))
        assertNull(ContactDirectoryRules.toMatchable("Draper 2"))
        assertNull(ContactDirectoryRules.toMatchable("ext. 1041"))
        assertNull(ContactDirectoryRules.toMatchable(""))
        assertNull(ContactDirectoryRules.toMatchable("*#"))
    }

    private val shared = directory(name = "Over100").copy(type = "TenantContactDirectory")
    private val hubspot = directory(name = "HubSpot").copy(type = "HubspotContactDirectory")

    private fun match(directoryId: String?, contactId: String) =
        ContactMatch(directoryId = directoryId, contactId = contactId)

    // As WI 36366: the server sent a HubSpot match first, then a match from a shared directory
    private val serverMatches = listOf(match(hubspot.id, "hubspot-contact"), match(shared.id, "contact-150"))

    @Test
    fun `matches from unknown, missing and HubSpot directories are denied`() {
        val directories = listOf(shared, hubspot)

        assertFalse(ContactDirectoryRules.isDirectoryDenied(directories, shared.id))
        assertTrue(ContactDirectoryRules.isDirectoryDenied(directories, hubspot.id))
        assertTrue(ContactDirectoryRules.isDirectoryDenied(directories, "server-only-source"))
        assertTrue(ContactDirectoryRules.isDirectoryDenied(directories, null))
        assertEquals(
            listOf(match(shared.id, "contact-150")),
            ContactDirectoryRules.filterDeniedMatches(directories, serverMatches)
        )
    }

    @Test
    fun `server matches wait for the directory list instead of all being denied`() {
        val directories = BehaviorSubject.create<List<ContactDirectoryModel>>()

        val result = ContactDirectoryRules.filterDeniedMatches(directories, serverMatches).test()
        result.assertNoValues()

        directories.onNext(listOf(shared, hubspot))
        result.assertResult(listOf(match(shared.id, "contact-150")))
    }

    @Test
    fun `server matches are filtered straight away once the directory list has loaded`() {
        val directories = BehaviorSubject.createDefault(listOf(shared, hubspot))

        ContactDirectoryRules.filterDeniedMatches(directories, serverMatches).test()
            .assertResult(listOf(match(shared.id, "contact-150")))
    }

    @Test
    fun `no server matches need no directory list`() {
        val directories = BehaviorSubject.create<List<ContactDirectoryModel>>()

        ContactDirectoryRules.filterDeniedMatches(directories, emptyList()).test()
            .assertResult(emptyList())
    }

    private fun contacts(count: Int) = (1..count).map { searchContact("c$it", "fullName" to "Contact $it") }

    @Test
    fun `only directories fetched up to the limit may hold more contacts`() {
        val full = directory("Over100")
        val short = directory("Under100")
        val empty = directory("Empty")
        val hubspot = directory("HubSpot").copy(type = "HubspotContactDirectory")

        assertEquals(
            listOf(full),
            ContactDirectoryRules.partlyFetchedDirectories(
                listOf(
                    full to contacts(ContactDirectoryRules.FETCHED_CONTACTS_LIMIT),
                    short to contacts(99),
                    empty to emptyList(),
                    hubspot to contacts(ContactDirectoryRules.FETCHED_CONTACTS_LIMIT)
                )
            )
        )
    }

    @Test
    fun `the personal directory is fetched 1000 contacts at a time, as the web client`() {
        val personalTyped = directory("Personal").copy(type = "PersonalContactDirectory")
        val users = directory("Users").copy(type = "UserContactDirectory")

        assertEquals(1000, ContactDirectoryRules.fetchedContactsLimit(personalTyped))
        assertEquals(100, ContactDirectoryRules.fetchedContactsLimit(directory("Shared")))
        assertEquals(100, ContactDirectoryRules.fetchedContactsLimit(users))
    }

    @Test
    fun `a personal directory may hold more contacts only once 1000 were fetched`() {
        // WI 37871: 100 personal contacts is a full list, not a truncated one
        val personalTyped = directory("Personal").copy(type = "PersonalContactDirectory")

        assertEquals(
            emptyList<ContactDirectoryModel>(),
            ContactDirectoryRules.partlyFetchedDirectories(listOf(personalTyped to contacts(999)))
        )
        assertEquals(
            listOf(personalTyped),
            ContactDirectoryRules.partlyFetchedDirectories(
                listOf(personalTyped to contacts(ContactDirectoryRules.PERSONAL_FETCHED_CONTACTS_LIMIT))
            )
        )
    }

    @Test
    fun `a number is searched for without its country code or trunk prefix`() {
        // Bug 37258: a contact stored either way contains the national significant number
        assertEquals("1617864367", ContactDirectoryRules.numberSearchText("01617864367", "GB"))
        assertEquals("1617864367", ContactDirectoryRules.numberSearchText("+441617864367", "GB"))
        assertEquals("1617864367", ContactDirectoryRules.numberSearchText("0161 786 4367", "GB"))
        assertEquals("1617864367", ContactDirectoryRules.numberSearchText("+44 (0)161 786-4367", "GB"))
        assertEquals("2025550123", ContactDirectoryRules.numberSearchText("+12025550123", "GB"))
        assertEquals("2025550123", ContactDirectoryRules.numberSearchText("(202) 555-0123", "US"))
    }

    @Test
    fun `extensions, feature codes and names are not searched for`() {
        assertNull(ContactDirectoryRules.numberSearchText("1040", "GB"))
        assertNull(ContactDirectoryRules.numberSearchText("*97", "GB"))
        assertNull(ContactDirectoryRules.numberSearchText("*1234567", "GB"))
        assertNull(ContactDirectoryRules.numberSearchText("Draper 2", "GB"))
        assertNull(ContactDirectoryRules.numberSearchText("", "GB"))
    }

    private fun searchContact(id: String, vararg fields: Pair<String, String>) = ContactItemModel(
        id,
        "dir-Personal",
        fields.map { (fieldId, value) -> FieldItemModel(fieldId, value) }
    )

    @Test
    fun `cached search matches any field, ignoring case`() {
        val byName = searchContact("c1", "fullName" to "Stewart Draper")
        val byCompany = searchContact("c2", "fullName" to "Pat Jones", "companyName" to "DRAPER Ltd")
        val byPhone = searchContact("c3", "fullName" to "Sam Smith", "phone1" to "+441234567890")
        val noMatch = searchContact("c4", "fullName" to "Alex Brown", "phone1" to "+449876543210")
        val cached = listOf(byName, byCompany, byPhone, noMatch)

        assertEquals(listOf(byName, byCompany), ContactDirectoryRules.searchCachedContacts(cached, "draper"))
        assertEquals(listOf(byPhone), ContactDirectoryRules.searchCachedContacts(cached, "4567"))
        assertEquals(emptyList<ContactItemModel>(), ContactDirectoryRules.searchCachedContacts(cached, "nobody"))
    }

    @Test
    fun `cached search matches each form of a Yiddish name (WI 36515)`() {
        val ligatures = searchContact("y1", "fullName" to "טעסט װײַס") // טעסט װײַס
        val letters = searchContact("y2", "fullName" to "טעסט ווייס") // טעסט ווייס
        val cached = listOf(ligatures, letters)

        // Letter pairs, ligatures, and no points in the search text
        assertEquals(cached, ContactDirectoryRules.searchCachedContacts(cached, "וויי"))
        assertEquals(cached, ContactDirectoryRules.searchCachedContacts(cached, "װײ"))
        assertEquals(cached, ContactDirectoryRules.searchCachedContacts(cached, "ייס"))
    }

    @Test
    fun `merged search keeps cached matches first and adds only new gateway matches`() {
        val first = searchContact("c1", "fullName" to "Draper One")
        val second = searchContact("c2", "fullName" to "Draper Two")
        // Beyond the first 100 cached contacts, so only the gateway finds it
        val beyondCache = searchContact("c150", "fullName" to "Draper Hundred-and-fifty")
        // The gateway's copy of a cached contact: same id, so it's a duplicate
        val secondFromServer = searchContact("c2", "fullName" to "Draper Two")

        val merged = ContactDirectoryRules.mergeSearchResults(
            listOf(first, second),
            listOf(beyondCache, secondFromServer, first)
        )

        assertEquals(listOf("c1", "c2", "c150"), merged.map { it.id })
        assertTrue(merged[1] === second)
    }

    @Test
    fun `selector order puts Personal first, then the other directories by name`() {
        val sales = directory(name = "Sales")
        val bulk = directory(name = "bulk test")
        val accounts = directory(name = "Accounts")

        val order = ContactDirectoryRules.selectorOrder(listOf(sales, personal, bulk, accounts))

        assertEquals(listOf("Personal", "Accounts", "bulk test", "Sales"), order.map { it.name })
    }

    @Test
    fun `selector order puts directories the selector doesn't list at the end, by name`() {
        val zz = directory(name = "ZZ Over100")
        val users = directory(name = "User Contact Directory").copy(type = "UserContactDirectory")
        val hubspot = directory(name = "Hubspot").copy(type = "HubspotContactDirectory")
        val accounts = directory(name = "Accounts")

        val order = ContactDirectoryRules.selectorOrder(listOf(users, zz, hubspot, personal, accounts))

        assertEquals(
            listOf("Personal", "Accounts", "ZZ Over100", "Hubspot", "User Contact Directory"),
            order.map { it.name }
        )
    }

    @Test
    fun `search sections follow the selector order, then users, then device contacts`() {
        val accounts = directory(name = "Accounts")
        val sales = directory(name = "Sales")
        val order = ContactDirectoryRules.selectorOrder(listOf(sales, accounts, personal))

        val personalRank = ContactDirectoryRules.searchSectionRank(order, personal.id, isUser = false)
        val accountsRank = ContactDirectoryRules.searchSectionRank(order, accounts.id, isUser = false)
        val salesRank = ContactDirectoryRules.searchSectionRank(order, sales.id, isUser = false)
        val unknownRank = ContactDirectoryRules.searchSectionRank(order, "dir-gone", isUser = false)
        val userRank = ContactDirectoryRules.searchSectionRank(order, null, isUser = true)
        val deviceRank = ContactDirectoryRules.searchSectionRank(order, null, isUser = false)

        assertEquals(
            listOf(personalRank, accountsRank, salesRank, unknownRank, userRank, deviceRank),
            listOf(personalRank, accountsRank, salesRank, unknownRank, userRank, deviceRank).sorted().distinct()
        )
    }

    @Test
    fun `merged search with nothing cached is the gateway's matches`() {
        val fromServer = listOf(searchContact("c150", "fullName" to "Draper"))

        assertEquals(fromServer, ContactDirectoryRules.mergeSearchResults(emptyList(), fromServer))
    }

    // Ported from iOS's ContactDirectoryRulesTests (AvatarUrl_*, WithAvatarUrl_*)

    @Test
    fun `avatar url gives a full url`() {
        val resources = "https://resource.xarios.dev/"

        assertEquals(
            "https://resource.xarios.dev/images/tenant-1/contact-images/c1.png",
            ContactDirectoryRules.avatarUrl(" /tenant-1/contact-images/c1.png ", resources)
        )
        assertEquals(
            "HTTPS://cdn.example.com/c1.png",
            ContactDirectoryRules.avatarUrl("HTTPS://cdn.example.com/c1.png", resources)
        )
        assertEquals(
            "http://cdn.example.com/c1.png",
            ContactDirectoryRules.avatarUrl("http://cdn.example.com/c1.png", null)
        )
        assertEquals("", ContactDirectoryRules.avatarUrl("tenant-1/contact-images/c1.png", " "))
        assertEquals("", ContactDirectoryRules.avatarUrl("tenant-1/contact-images/c1.png", null))
        assertEquals("", ContactDirectoryRules.avatarUrl("  ", resources))
        assertEquals("", ContactDirectoryRules.avatarUrl(null, resources))
    }

    @Test
    fun `avatar url adds the version`() {
        val resources = "https://resource.xarios.dev"

        assertEquals(
            "https://resource.xarios.dev/images/tenant-1/contact-images/c1.png?t=1700000000000",
            ContactDirectoryRules.avatarUrl("tenant-1/contact-images/c1.png", resources, 1700000000000)
        )
        assertEquals(
            "https://cdn.example.com/c1.png?sig=abc&t=42",
            ContactDirectoryRules.avatarUrl("https://cdn.example.com/c1.png?sig=abc", resources, 42)
        )
        assertEquals("", ContactDirectoryRules.avatarUrl("", resources, 42))
    }

    @Test
    fun `with avatar url sets only the avatar field`() {
        val contact = ContactItemModel(
            id = "c1",
            directoryId = "dir-Personal",
            fields = listOf(
                FieldItemModel("fullName", "Ada"),
                FieldItemModel("phone1", "+441234567890"),
                FieldItemModel("avatar", "tenant-1/contact-images/c1.png")
            )
        ).also { it.isInFavourites = true }

        val result = ContactDirectoryRules.withAvatarUrl(contact, "https://resource.xarios.dev", 7)

        assertEquals(
            listOf(
                FieldItemModel("fullName", "Ada"),
                FieldItemModel("phone1", "+441234567890"),
                FieldItemModel("avatar", "https://resource.xarios.dev/images/tenant-1/contact-images/c1.png?t=7")
            ),
            result.fields
        )
        assertEquals("c1", result.id)
        assertEquals("dir-Personal", result.directoryId)
        assertTrue(result.isInFavourites)
    }

    @Test
    fun `with avatar url leaves no picture empty`() {
        val empty = ContactItemModel(
            id = "c1",
            fields = listOf(FieldItemModel("fullName", "Ada"), FieldItemModel("avatar", ""))
        )
        val none = ContactItemModel(id = "c2", fields = listOf(FieldItemModel("fullName", "Bob")))

        assertEquals(
            listOf(FieldItemModel("fullName", "Ada"), FieldItemModel("avatar", "")),
            ContactDirectoryRules.withAvatarUrl(empty, "https://resource.xarios.dev", 7).fields
        )
        assertEquals(none, ContactDirectoryRules.withAvatarUrl(none, "https://resource.xarios.dev", 7))
    }

    @Test
    fun `lists a number once when several phone fields hold it`() {
        assertEquals(
            listOf("07977502880"),
            ContactDirectoryRules.uniquePhoneNumbers(listOf("07977502880", "07977502880", "07977502880"), "GB")
        )
    }

    @Test
    fun `treats national, international and spaced spellings of one number as the same`() {
        assertEquals(
            listOf("07977 502880"),
            ContactDirectoryRules.uniquePhoneNumbers(listOf("07977 502880", "+447977502880", "07977-502-880"), "GB")
        )
    }

    @Test
    fun `keeps different phone numbers in field order`() {
        assertEquals(
            listOf("07977502880", "01234567890"),
            ContactDirectoryRules.uniquePhoneNumbers(listOf("07977502880", "01234567890", "07977502880"), "GB")
        )
    }

    @Test
    fun `drops blank phone numbers`() {
        assertEquals(
            listOf("201"),
            ContactDirectoryRules.uniquePhoneNumbers(listOf("", "  ", null, "201"), "GB")
        )
    }

    @Test
    fun `matches short extensions and feature codes as written`() {
        assertEquals(
            listOf("201", "*72", "202"),
            ContactDirectoryRules.uniquePhoneNumbers(listOf("201", "201", "*72", "*72", "202"), "GB")
        )
    }
}
