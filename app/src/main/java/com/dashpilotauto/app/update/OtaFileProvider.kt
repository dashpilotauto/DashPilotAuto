package com.dashpilotauto.app.update

import androidx.core.content.FileProvider

/**
 * Subclase dedicada para el authority "${applicationId}.ota.fileprovider"
 * evitando colisión con el FileProvider principal en AndroidManifest.
 */
class OtaFileProvider : FileProvider()
