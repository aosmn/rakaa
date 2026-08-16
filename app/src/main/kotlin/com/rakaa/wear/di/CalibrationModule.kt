package com.rakaa.wear.di

import com.rakaa.wear.calibration.CalibrationSampleCapturer
import com.rakaa.wear.calibration.RealCalibrationSampleCapturer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CalibrationModule {
    @Binds
    @Singleton
    abstract fun bindCalibrationSampleCapturer(impl: RealCalibrationSampleCapturer): CalibrationSampleCapturer
}
