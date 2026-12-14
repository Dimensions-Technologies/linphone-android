package org.linphone.activities.main.contact.viewmodels

import org.linphone.LinphoneApplication.Companion.coreContext
import org.linphone.R
import org.linphone.activities.main.contact.data.ContactAdditionalData
import org.linphone.core.Factory
import org.linphone.core.Friend
import org.linphone.core.SubscribePolicy
import org.linphone.environment.DimensionsEnvironmentService
import org.linphone.models.contact.CallAvatarRules
import org.linphone.models.contact.ContactDirectoryModel
import org.linphone.models.contact.ContactDirectoryRules
import org.linphone.models.contact.ContactItemModel
import org.linphone.models.contact.DirectoryFieldTypes
import org.linphone.models.search.UserDataModel
import org.linphone.models.usergroup.GroupUserSummaryModel
import org.linphone.models.usergroup.UserGroupModel
import org.linphone.services.DirectoriesService
import org.linphone.services.PhoneFormatterService
import org.linphone.services.PresenceService

class UserGroupViewModel(
    userGroupModel: UserGroupModel
) {
    var id: String = ""
    var name: String = ""
    var friends: ArrayList<Friend> = arrayListOf()
    var isFavorites: Boolean = false

    // Set when the group shows a contact directory's contacts (the Personal directory) rather than a user group.
    var directory: ContactDirectoryModel? = null

    companion object {
        const val FAVORITES_GROUP_NAME: String = "CosmosPersonalUserGroupFavoritesName"
        const val SEARCH_RESULTS_GROUP_NAME: String = "SearchResultsGroupName"
        const val ANDROID_CONTACTS_GROUP_NAME: String = "AndroidContactsGroupName"
        const val EMPTY_USERGROUP_ID: String = "EMPTY"

        private val hiddenFieldTypes = setOf(
            DirectoryFieldTypes.BLF,
            DirectoryFieldTypes.AVATAR,
            DirectoryFieldTypes.ID
        )

        fun createFriendFromGroupUserSummaryModel(
            user: GroupUserSummaryModel
        ): Friend {
            val friend = coreContext.core.createFriend()

            friend.refKey = user.id
            friend.name = user.name

            val phoneNumberWithLabel = Factory.instance()
                .createFriendPhoneNumber(
                    user.presenceId,
                    coreContext.context.resources.getString(R.string.contacts_phoneType_work)
                )
            friend.addPhoneNumberWithLabel(phoneNumberWithLabel)

            // The user groups give the picture's path under the environment's resources, as iOS and
            // the web client turn into its URL. Shown through getPictureUri, as the user isn't an
            // Android contact.
            CallAvatarRules.profileImageUrl(
                user.profileImagePath,
                DimensionsEnvironmentService.getInstance(coreContext.context).getCurrentEnvironment()?.resourcesBlobUrl
            )?.let { friend.photo = it }

            // Disable short term presence
            friend.isSubscribesEnabled = false
            friend.incSubscribePolicy = SubscribePolicy.SPDeny

            val presenceObservable = PresenceService.getInstance(coreContext.context).getUserPresenceStream(
                user.id
            )

            friend.userData = UserDataModel(
                null,
                user,
                arrayListOf(),
                user.isInFavourites,
                presenceObservable
            )

            return friend
        }

        fun createFriendFromContactItemModel(
            contactItemModel: ContactItemModel
        ): Friend {
            val friend = coreContext.core.createFriend()

            val contactDirectoryModels = DirectoriesService.getInstance(coreContext.context).contactDirectoriesSubject.value
            val contactDirectoryModel = contactDirectoryModels?.singleOrNull { x -> x.id == contactItemModel.directoryId }

            val fieldDictionary = contactItemModel.fields.associateBy(
                { it.id },
                { it.value }
            )

            friend.refKey = contactItemModel.id
            friend.name = fieldDictionary[ContactItemModel.FULL_NAME] ?: ""

            friend.organization = fieldDictionary[ContactItemModel.ORGANIZATION] ?: ""

            val phoneNumbers = ContactDirectoryRules.uniquePhoneNumbers(
                listOf(
                    fieldDictionary[ContactItemModel.PHONE1],
                    fieldDictionary[ContactItemModel.PHONE2],
                    fieldDictionary[ContactItemModel.PHONE3],
                    fieldDictionary[ContactItemModel.PHONE4]
                ),
                PhoneFormatterService.getInstance(coreContext.context).getPbxCountryCode()
            )

            for (phoneNumber in phoneNumbers) {
                val phoneNumberWithLabel = Factory.instance()
                    .createFriendPhoneNumber(
                        phoneNumber,
                        coreContext.context.resources.getString(R.string.contacts_phoneType_work)
                    )

                friend.addPhoneNumberWithLabel(phoneNumberWithLabel)
            }

            if (fieldDictionary.keys.contains(ContactItemModel.AVATAR_URL)) {
                // TODO #25806 - When converted to ContactViewModel the photo doesn't appear to be taken into account
                friend.photo = fieldDictionary[ContactItemModel.AVATAR_URL]
            }

            // Disable short term presence
            friend.isSubscribesEnabled = false
            friend.incSubscribePolicy = SubscribePolicy.SPDeny

            var additionalData = arrayListOf<ContactAdditionalData>()
            if (contactDirectoryModel != null) {
                val fieldExclusions = arrayOf(
                    "fullName",
                    "companyName",
                    "phone1",
                    "phone2",
                    "phone3",
                    "phone4",
                    "avatar"
                )

//          NOTE:IOS uses all the fields?
//                for (displayField in contactDirectoryModel.displayFields) {
//                    if (fieldExclusions.contains(displayField)) continue
//
//                    val fieldDefinition = contactDirectoryModel.fields.singleOrNull { x -> x.id == displayField }
//                    if (fieldDefinition != null) {
//                        val fieldValue = fieldDictionary[fieldDefinition.id]
//                        if (fieldValue != null) {
//                            additionalData.add(
//                                ContactAdditionalData(
//                                    fieldDefinition.id,
//                                    fieldDefinition.name,
//                                    fieldValue
//                                )
//                            )
//                        }
//                    }
//                }

                for (fieldDefinition in contactDirectoryModel.fields) {
                    if (fieldExclusions.contains(fieldDefinition.id)) continue
                    // Shown on their own ("Internal number") or not at all
                    if (fieldDefinition.definitionType in hiddenFieldTypes) continue

                    val fieldValue = fieldDictionary[fieldDefinition.id]
                    if (fieldValue != null) {
                        additionalData.add(
                            ContactAdditionalData(
                                fieldDefinition.id,
                                fieldDefinition.name,
                                fieldValue,
                                fieldDefinition.definitionType
                            )
                        )
                    }
                }

                val fieldSortOrder = arrayOf(
                    "title", "fullName", "companyName", "jobTitle",
                    "phone1", "phone2", "phone3", "phone4", "email", "crmId",
                    "field1", "field2", "field3", "field4", "field5",
                    "field6", "field7", "field8", "field9", "field10",
                    "avatar"
                )

                val comparator = Comparator<ContactAdditionalData> { item1, item2 ->
                    fieldSortOrder.indexOf(item1.key) - fieldSortOrder.indexOf(item2.key)
                }

                additionalData = ArrayList(additionalData.sortedWith(comparator))
            }

            friend.userData = UserDataModel(contactItemModel, null, additionalData, false, null)

            return friend
        }

        fun empty(): UserGroupViewModel {
            return UserGroupViewModel(
                UserGroupModel(EMPTY_USERGROUP_ID, EMPTY_USERGROUP_ID, emptyList(), emptyList())
            )
        }
    }

    init {
        id = userGroupModel.id
        name = userGroupModel.name

        if (userGroupModel.id != ANDROID_CONTACTS_GROUP_NAME) {
            if (name == FAVORITES_GROUP_NAME) {
                name = coreContext.context.resources.getString(R.string.contacts_favoritesGroup)
                isFavorites = true
            }

            userGroupModel.users.forEach {
                friends.add(createFriendFromGroupUserSummaryModel(it))
            }

            userGroupModel.contacts.forEach {
                friends.add(createFriendFromContactItemModel(it))
            }
        }
    }

    fun count(): Int {
        return friends.count()
    }

    override fun toString(): String {
        return name
    }
}
