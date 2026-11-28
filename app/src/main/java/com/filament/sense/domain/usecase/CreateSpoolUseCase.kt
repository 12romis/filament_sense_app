package com.filament.sense.domain.usecase

import com.filament.sense.domain.repository.SpoolRepository
import javax.inject.Inject

class CreateSpoolUseCase @Inject constructor(
    private val spoolRepository: SpoolRepository,
) {
    suspend operator fun invoke(
        name: String,
        colorArgb: Int,
        nominalWeight: Int,
        coreWeight: Int?,
        startNet: Int?,
        registerOnDevice: Boolean,
    ) = spoolRepository.createSpool(name, colorArgb, nominalWeight, coreWeight, startNet, registerOnDevice)
}
