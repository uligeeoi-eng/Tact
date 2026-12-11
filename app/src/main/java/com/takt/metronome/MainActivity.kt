package com.takt.metronome

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.takt.metronome.ui.TaktRoot

class MainActivity : ComponentActivity(), PermissionHost {
    private var micCallback: ((Boolean) -> Unit)? = null
    private val micLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micCallback?.invoke(granted)
        micCallback = null
    }

    private val model: AppModel get() = (application as TaktApp).model

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        model.host = this
        setContent { TaktRoot(model) }
    }

    override fun onStart() { super.onStart(); model.onForeground(true) }

    override fun onStop() { model.onForeground(false); super.onStop() }

    override fun onDestroy() {
        if (model.host === this) model.host = null
        super.onDestroy()
    }

    override fun hasMic() = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    override fun requestMic(cb: (Boolean) -> Unit) {
        micCallback = cb
        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    override fun micRationale() = ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.RECORD_AUDIO)
}
