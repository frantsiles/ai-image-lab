# Modelos

Aquí van los modelos descargados para pruebas (`.tflite`, `.onnx`, `.gguf`, etc.).
No se versionan en git por su tamaño. Anota abajo cada modelo que uses: nombre, origen, licencia y tamaño.

| Modelo | Uso | Origen | Licencia | Tamaño |
|---|---|---|---|---|
| selfie_segmenter (float16) | Quitar fondo (personas) | [MediaPipe](https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/latest/selfie_segmenter.tflite) — lo descarga Gradle (`:ai:mediapipe`) | Apache 2.0 | 250 KB |
| Real-ESRGAN General x4v3 (float, Qualcomm AI Hub v0.68.0) | Mejorar resolución ×4 | [Qualcomm AI Hub](https://huggingface.co/qualcomm/Real-ESRGAN-General-x4v3) — lo descarga Gradle (`:ai:litert`) | BSD-3-Clause ([original](https://github.com/xinntao/Real-ESRGAN/blob/master/LICENSE)) | 4,7 MB |
| MI-GAN 512 Places2 (fp16) | Borrar objetos | [litert-community](https://huggingface.co/litert-community/MI-GAN-512-Places2-LiteRT) — lo descarga Gradle (`:ai:litert`) | MIT ([original](https://github.com/Picsart-AI-Research/MI-GAN)) | 16 MB |
| big-LaMa 512 Places2 (fp16, grafo para GPU) | Borrar objetos (huecos grandes) | [AtlasPilotPuppy1/big-lama-gpu-litert](https://huggingface.co/AtlasPilotPuppy1/big-lama-gpu-litert) — lo descarga Gradle (`:ai:litert`) y verifica su SHA-256 | Apache-2.0 ([original](https://github.com/advimman/lama)); pesos entrenados con Places2 | 104 MB |
| MagicTouch v2 (int8, `interactive_segmentation.task`) | Ajustar la marca al contorno del objeto | [MediaPipe](https://storage.googleapis.com/mediapipe-models/interactive_segmenter_v2/magic_touch/int8/latest/interactive_segmentation.task) — lo descarga Gradle (`:ai:mediapipe`) | Apache 2.0 (según la [ficha de litert-community](https://huggingface.co/litert-community/MediaPipe-InteractiveSegmenter-MagicTouch)) | 30,5 MB |
| MobileNet-V3 Small (embeddings, 1024-d) | Puntuar candidatos de borrado | [MediaPipe](https://storage.googleapis.com/mediapipe-models/image_embedder/mobilenet_v3_small/float32/latest/mobilenet_v3_small.tflite) — lo descarga Gradle (`:ai:mediapipe`) | Apache 2.0 ([ficha](https://huggingface.co/litert-community/MediaPipe-ImageEmbedder-MobileNet-V3-Small)) | 4,1 MB |
