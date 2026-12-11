<div align="center">
<img width="1200" height="475" alt="GHBanner" src="https://ai.google.dev/static/site-assets/images/share-ais-513315318.png" />
</div>

# Run and deploy your AI Studio app

This contains everything you need to run your app locally.

View your app in AI Studio: https://ai.studio/apps/52d59025-07ee-4fc7-b534-d641920e8d02

## Run Locally

**Prerequisites:**  [Android Studio](https://developer.android.com/studio)


1. Open Android Studio
2. Select **Open** and choose the directory containing this project
3. Allow Android Studio to fix any incompatibilities as it imports the project.
4. Create a file named `.env` in the project directory and set both `GROQ_API_KEY` and `GEMINI_API_KEY` in that file (see `.env.example` for the variable names). The Groq key uses the Groq API; Gemini uses the Gemini Developer API.
5. Remove this line from the app's `build.gradle.kts` file: `signingConfig = signingConfigs.getByName("debugConfig")`
6. Run the app on an emulator or physical device
7. If you have already published your app in AI Studio, please [request upload key reset](https://support.google.com/googleplay/android-developer/answer/9842756#zippy=%2Crequest-an-upload-key-reset) in Google Play Console.


## AI Provider Configuration

- Local testing: create `.env` in the project root with `GROQ_API_KEY` and `GEMINI_API_KEY`.
- GitHub Actions: add repository secrets named `GROQ_API_KEY` and `GEMINI_API_KEY`.
- The `.env` file is gitignored. Do not commit it.
- Keys embedded into an APK can be extracted. Use a backend proxy before distributing the app.
- The supplied `gsk_` credential is configured for Groq, not xAI Grok.
