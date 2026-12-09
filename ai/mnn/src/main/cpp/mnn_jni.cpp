// Puente JNI mínimo y genérico sobre la API de módulos de MNN (Express).
// Kotlin decide qué modelos cargar y cuándo; aquí solo se cargan, ejecutan y liberan.
// Los errores se lanzan como IllegalStateException: no se devuelven punteros nulos a Kotlin.
#include <jni.h>
#include <MNN/Interpreter.hpp>
#include <MNN/expr/Executor.hpp>
#include <MNN/expr/ExprCreator.hpp>
#include <MNN/expr/Module.hpp>
#include <cstring>
#include <memory>
#include <string>
#include <vector>

using namespace MNN;
using namespace MNN::Express;

namespace {

struct JniRuntime {
    std::shared_ptr<Executor::RuntimeManager> manager;
    bool hasCache = false;
};

struct LoadedModule {
    std::shared_ptr<Module> module;
    JniRuntime* runtime;
};

void throwState(JNIEnv* env, const std::string& message) {
    jclass cls = env->FindClass("java/lang/IllegalStateException");
    env->ThrowNew(cls, message.c_str());
}

std::string toString(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

std::vector<int> toShape(JNIEnv* env, jintArray shape) {
    jsize n = env->GetArrayLength(shape);
    std::vector<int> dims(n);
    env->GetIntArrayRegion(shape, 0, n, dims.data());
    return dims;
}

size_t elementCount(const std::vector<int>& dims) {
    size_t count = 1;
    for (int d : dims) count *= static_cast<size_t>(d);
    return count;
}

}  // namespace

extern "C" {

// backend: MNNForwardType (0 = CPU, 3 = OpenCL). precision: BackendConfig::PrecisionMode.
// memory: BackendConfig::MemoryMode. winogradLevel < 0 deja el valor de MNN.
JNIEXPORT jlong JNICALL
Java_com_frantsiles_aiimagelab_ai_mnn_MnnNative_createRuntime(
        JNIEnv* env, jobject, jint backend, jint threads, jint precision, jint memory,
        jint winogradLevel, jstring cachePath) {
    ScheduleConfig config;
    config.type = static_cast<MNNForwardType>(backend);
    config.numThread = threads;
    if (config.type == MNN_FORWARD_OPENCL) {
        // Ajuste rápido de kernels: el normal tarda minutos en la primera ejecución
        config.mode = MNN_GPU_MEMORY_BUFFER | MNN_GPU_TUNING_FAST;
    }
    BackendConfig backendConfig;
    backendConfig.precision = static_cast<BackendConfig::PrecisionMode>(precision);
    backendConfig.memory = static_cast<BackendConfig::MemoryMode>(memory);
    config.backendConfig = &backendConfig;

    auto runtime = new JniRuntime();
    runtime->manager.reset(Executor::RuntimeManager::createRuntimeManager(config));
    if (!runtime->manager) {
        delete runtime;
        throwState(env, "MNN no pudo crear el runtime");
        return 0;
    }
    if (winogradLevel >= 0) {
        runtime->manager->setHint(Interpreter::WINOGRAD_MEMORY_LEVEL, winogradLevel);
    }
    std::string cache = toString(env, cachePath);
    if (!cache.empty()) {
        runtime->manager->setCache(cache);
        runtime->hasCache = true;
    }
    return reinterpret_cast<jlong>(runtime);
}

JNIEXPORT void JNICALL
Java_com_frantsiles_aiimagelab_ai_mnn_MnnNative_releaseRuntime(JNIEnv*, jobject, jlong handle) {
    delete reinterpret_cast<JniRuntime*>(handle);
}

JNIEXPORT jlong JNICALL
Java_com_frantsiles_aiimagelab_ai_mnn_MnnNative_loadModule(
        JNIEnv* env, jobject, jlong runtimeHandle, jstring path, jobjectArray inputNames, jstring outputName) {
    auto runtime = reinterpret_cast<JniRuntime*>(runtimeHandle);
    std::vector<std::string> inputs;
    jsize n = env->GetArrayLength(inputNames);
    for (jsize i = 0; i < n; ++i) {
        auto name = static_cast<jstring>(env->GetObjectArrayElement(inputNames, i));
        inputs.push_back(toString(env, name));
        env->DeleteLocalRef(name);
    }
    std::string file = toString(env, path);
    std::shared_ptr<Module> module(Module::load(inputs, {toString(env, outputName)}, file.c_str(), runtime->manager));
    if (!module) {
        throwState(env, "MNN no pudo cargar " + file);
        return 0;
    }
    return reinterpret_cast<jlong>(new LoadedModule{module, runtime});
}

JNIEXPORT void JNICALL
Java_com_frantsiles_aiimagelab_ai_mnn_MnnNative_releaseModule(JNIEnv*, jobject, jlong handle) {
    delete reinterpret_cast<LoadedModule*>(handle);
}

// inputs: cada elemento es FloatArray o IntArray; shapes: la forma NCHW de cada uno.
// Devuelve la única salida como float.
JNIEXPORT jfloatArray JNICALL
Java_com_frantsiles_aiimagelab_ai_mnn_MnnNative_forward(
        JNIEnv* env, jobject, jlong handle, jobjectArray inputs, jobjectArray shapes) {
    auto loaded = reinterpret_cast<LoadedModule*>(handle);
    jclass floatArrayClass = env->FindClass("[F");
    jclass intArrayClass = env->FindClass("[I");
    jsize n = env->GetArrayLength(inputs);
    std::vector<VARP> vars;
    for (jsize i = 0; i < n; ++i) {
        jobject data = env->GetObjectArrayElement(inputs, i);
        auto shapeArray = static_cast<jintArray>(env->GetObjectArrayElement(shapes, i));
        auto dims = toShape(env, shapeArray);
        size_t count = elementCount(dims);
        if (env->IsInstanceOf(data, floatArrayClass)) {
            auto array = static_cast<jfloatArray>(data);
            if (static_cast<size_t>(env->GetArrayLength(array)) != count) {
                throwState(env, "La entrada " + std::to_string(i) + " no coincide con su forma");
                return nullptr;
            }
            auto var = _Input(dims, NCHW, halide_type_of<float>());
            env->GetFloatArrayRegion(array, 0, static_cast<jsize>(count), var->writeMap<float>());
            vars.push_back(var);
        } else if (env->IsInstanceOf(data, intArrayClass)) {
            auto array = static_cast<jintArray>(data);
            if (static_cast<size_t>(env->GetArrayLength(array)) != count) {
                throwState(env, "La entrada " + std::to_string(i) + " no coincide con su forma");
                return nullptr;
            }
            auto var = _Input(dims, NCHW, halide_type_of<int>());
            env->GetIntArrayRegion(array, 0, static_cast<jsize>(count), var->writeMap<int>());
            vars.push_back(var);
        } else {
            throwState(env, "Tipo de entrada no soportado en la posición " + std::to_string(i));
            return nullptr;
        }
        env->DeleteLocalRef(data);
        env->DeleteLocalRef(shapeArray);
    }

    auto outputs = loaded->module->onForward(vars);
    if (outputs.empty() || outputs[0] == nullptr) {
        throwState(env, "MNN no devolvió salida");
        return nullptr;
    }
    auto output = _Convert(outputs[0], NCHW);
    auto info = output->getInfo();
    const float* values = output->readMap<float>();
    if (info == nullptr || values == nullptr) {
        throwState(env, "No se pudo leer la salida");
        return nullptr;
    }
    if (loaded->runtime->hasCache) loaded->runtime->manager->updateCache();

    auto result = env->NewFloatArray(static_cast<jsize>(info->size));
    if (result == nullptr) return nullptr;  // OutOfMemoryError ya lanzado por la JVM
    env->SetFloatArrayRegion(result, 0, static_cast<jsize>(info->size), values);
    return result;
}

}  // extern "C"
