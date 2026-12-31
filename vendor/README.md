- onnxruntime 1.23.2 (MIT): only the Java side is here, from
  github.com/microsoft/onnxruntime, with four lambdas written out, because the dex tool here is too old for them,
  and with loading from a folder of the app's own. The app fetches the library itself (voice/Engine.java).
- The networks are Spleeter 2 stems by Deezer (MIT), as ONNX in half precision. The app fetches them itself (voice/Package.java).
