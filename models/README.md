# Modelos

Aquí van los modelos descargados para pruebas (`.tflite`, `.onnx`, `.gguf`, etc.).
No se versionan en git por su tamaño. Anota abajo cada modelo que uses: nombre, origen, licencia y tamaño.

| Modelo | Uso | Origen | Licencia | Tamaño |
|---|---|---|---|---|
| selfie_segmenter (float16) | Quitar fondo (personas) | [MediaPipe](https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/latest/selfie_segmenter.tflite) — lo descarga Gradle (`:ai:mediapipe`) | Apache 2.0 | 250 KB |
| Real-ESRGAN General x4v3 (float, Qualcomm AI Hub v0.68.0) | Mejorar resolución ×4 | [Qualcomm AI Hub](https://huggingface.co/qualcomm/Real-ESRGAN-General-x4v3) — lo descarga Gradle (`:ai:litert`) | BSD-3-Clause ([original](https://github.com/xinntao/Real-ESRGAN/blob/master/LICENSE)) | 4,7 MB |
