package com.maat.legal

import com.maat.legal.lessons.SignedInUser
import com.maat.legal.ui.SettingsCloudViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * إعدادات السحابة: السحب بيحط الخريطة في الحالة، وفشله بيسيب الخريطة null من غير ما يرمي، ومفيش
 * حساب معناه مفيش نداء أصلًا.
 *
 * The cloud settings: the pull puts the map in the state, a failed pull leaves the map null without
 * throwing, and no account means no call at all.
 */
class SettingsCloudViewModelTest {

    private val me = SignedInUser("s1", "student@example.com", "يوسف")

    private class CloudFake(user: SignedInUser?) : FakeBackend(user) {
        var cloud: Result<Map<String, Any>?> = Result.success(null)
        var reads = 0
        var cloudWrites = 0
        override fun getUserSettings(user: SignedInUser, done: (Result<Map<String, Any>?>) -> Unit) {
            reads++
            done(cloud)
        }
        override fun saveUserSettings(user: SignedInUser, values: Map<String, Any>, done: (Result<Unit>) -> Unit) {
            cloudWrites++
            done(Result.success(Unit))
        }
    }

    @Test fun theCloudMapLandsInTheState() {
        val fake = CloudFake(me)
        fake.cloud = Result.success(mapOf("fontScale" to 1.2f))
        val vm = SettingsCloudViewModel(fake)

        vm.pull()

        assertTrue(vm.state.value.loaded)
        assertEquals(1.2f, vm.state.value.map?.get("fontScale"))
    }

    @Test fun aFailedPullLeavesNoMap() {
        val fake = CloudFake(me)
        fake.cloud = Result.failure(IllegalStateException("NETWORK"))
        val vm = SettingsCloudViewModel(fake)

        vm.pull()

        assertTrue(vm.state.value.loaded)
        assertNull(vm.state.value.map)
    }

    @Test fun noAccountMeansNoCall() {
        val fake = CloudFake(null)
        val vm = SettingsCloudViewModel(fake)

        vm.pull()
        vm.push(mapOf("fontScale" to 1f))

        assertEquals(0, fake.reads)
        assertEquals(0, fake.cloudWrites)
    }
}
