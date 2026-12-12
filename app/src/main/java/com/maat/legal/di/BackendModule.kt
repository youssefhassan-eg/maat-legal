package com.maat.legal.di

import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.SubmissionService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * الباك إند اللي الشاشات بتاخده. اللي بيتقدّم هو نفس الكائن اللي [SubmissionService] بيشتغل عليه،
 * مش نسخة تانية: التطبيق كله بيقرا من مكان واحد، والاختبارات بتستبدله من نفس المكان زي ما كانت.
 *
 * The backend the screens take. What is provided is the same object [SubmissionService] works with,
 * not a second one: the whole app reads from one place, and the tests swap it from that same place
 * the way they always did.
 */
@Module
@InstallIn(SingletonComponent::class)
object BackendModule {

    @Provides
    @Singleton
    fun submissionBackend(): SubmissionBackend = SubmissionService.backend
}
