//! What Android hands the bridge once, before the first client: the app's `Context`, which the system's certificate
//! verifier asks (`install_platform_tls`). Called from `NativeSetup` in the Android app.

use jni::errors::ThrowRuntimeExAndDefault;
use jni::objects::{JClass, JObject};
use jni::EnvUnowned;

#[no_mangle]
pub extern "system" fn Java_io_github_dominikponniah_verso_NativeSetup_init<'local>(
    mut env: EnvUnowned<'local>,
    _class: JClass<'local>,
    context: JObject<'local>,
) {
    env.with_env(|env| rustls_platform_verifier::android::init_with_env(env, context))
        .resolve::<ThrowRuntimeExAndDefault>();
}
