#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"

#include <jni.h>
#include <android/log.h>
#include <memory>

namespace {
std::unique_ptr<discordpp::Client> linkedClient;
std::unique_ptr<discordpp::Client> revokeClient;
constexpr uint64_t applicationId = 1579150081473519730ULL;
constexpr char redirectUri[] = "discord-1579150081473519730:/authorize/callback";
enum class LinkState { Local, Connecting, Ready, Error, Reconnecting };
LinkState linkState = LinkState::Local;
uint64_t linkGeneration = 0;
std::string refreshToken;
bool refreshChanged = false;

std::string utf8(JNIEnv* env, jbyteArray bytes) {
    std::string result(env->GetArrayLength(bytes), '\0');
    env->GetByteArrayRegion(bytes, 0, static_cast<jsize>(result.size()),
                            reinterpret_cast<jbyte*>(result.data()));
    return result;
}

std::string field(JNIEnv* env, jobjectArray fields, int index) {
    auto bytes = static_cast<jbyteArray>(env->GetObjectArrayElement(fields, index));
    auto result = utf8(env, bytes);
    env->DeleteLocalRef(bytes);
    return result;
}

void addButton(discordpp::Activity& activity, std::string label, std::string url) {
    if (label.empty() || url.empty()) return;
    discordpp::ActivityButton button;
    button.SetLabel(label);
    button.SetUrl(url);
    activity.AddButton(button);
}

bool isCurrent(uint64_t attempt) {
    return attempt == linkGeneration && linkedClient && linkState != LinkState::Error;
}

void refresh(uint64_t attempt);

void onToken(uint64_t attempt, const discordpp::ClientResult& result, std::string access,
             std::string refreshValue, discordpp::AuthorizationTokenType type) {
    if (!isCurrent(attempt)) return;
    if (!result.Successful() || access.empty()) {
        if (static_cast<int>(result.Status()) == 400 || static_cast<int>(result.Status()) == 401) {
            refreshToken.clear();
            refreshChanged = true;
        }
        linkState = LinkState::Error;
        return;
    }
    if (!refreshValue.empty()) {
        refreshToken = std::move(refreshValue);
        refreshChanged = true;
    }
    linkedClient->UpdateToken(type, access, [attempt](const discordpp::ClientResult& update) {
        if (!isCurrent(attempt)) return;
        if (!update.Successful()) {
            linkState = LinkState::Error;
        } else if (linkedClient->GetStatus() == discordpp::Client::Status::Disconnected) {
            linkedClient->Connect();
        }
    });
}

auto tokenCallback(uint64_t attempt) {
    return [attempt](discordpp::ClientResult result, std::string access, std::string refreshValue,
                     discordpp::AuthorizationTokenType type, int32_t, std::string) {
        onToken(attempt, result, std::move(access), std::move(refreshValue), type);
    };
}

void refresh(uint64_t attempt) {
    if (!isCurrent(attempt)) return;
    if (refreshToken.empty()) {
        linkState = LinkState::Error;
        return;
    }
    linkedClient->RefreshToken(applicationId, refreshToken, tokenCallback(attempt));
}

uint64_t beginLink() {
    const auto attempt = ++linkGeneration;
    if (linkedClient) {
        linkedClient->ClearRichPresence();
        linkedClient->Disconnect();
    }
    linkedClient = std::make_unique<discordpp::Client>();
    linkedClient->SetApplicationId(applicationId);
    linkState = LinkState::Connecting;
    linkedClient->SetStatusChangedCallback([attempt](auto status, auto error, int32_t) {
        if (!isCurrent(attempt)) return;
        using Status = discordpp::Client::Status;
        if (status == Status::Ready) linkState = LinkState::Ready;
        else if (status == Status::Reconnecting) linkState = LinkState::Reconnecting;
        else if (status == Status::Disconnected && error != discordpp::Client::Error::None) {
            linkState = LinkState::Error;
        }
    });
    linkedClient->SetTokenExpirationCallback([attempt]() { refresh(attempt); });
    return attempt;
}
}

extern "C" JNIEXPORT void JNICALL
Java_com_music_bitchord_data_discord_LocalDiscordPresence_linkNative(JNIEnv*, jobject) {
    const auto attempt = beginLink();
    auto verifier = linkedClient->CreateAuthorizationCodeVerifier();
    discordpp::AuthorizationArgs args;
    args.SetClientId(applicationId);
    args.SetScopes(discordpp::Client::GetDefaultPresenceScopes());
    args.SetCodeChallenge(verifier.Challenge());
    linkedClient->Authorize(args, [attempt, verifier](discordpp::ClientResult result,
                                                      std::string code, std::string callbackUri) {
        if (!isCurrent(attempt)) return;
        if (!result.Successful() || code.empty() || callbackUri != redirectUri) {
            linkState = LinkState::Error;
            return;
        }
        linkedClient->GetToken(applicationId, code, verifier.Verifier(), callbackUri, tokenCallback(attempt));
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_music_bitchord_data_discord_LocalDiscordPresence_resumeLinkNative(
    JNIEnv* env, jobject, jstring saved
) {
    const char* value = env->GetStringUTFChars(saved, nullptr);
    if (!value) return;
    refreshToken = value;
    env->ReleaseStringUTFChars(saved, value);
    refresh(beginLink());
}

extern "C" JNIEXPORT jint JNICALL
Java_com_music_bitchord_data_discord_LocalDiscordPresence_linkStateNative(JNIEnv*, jobject) {
    return static_cast<jint>(linkState);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_music_bitchord_data_discord_LocalDiscordPresence_takeRefreshNative(JNIEnv* env, jobject) {
    if (!refreshChanged) return nullptr;
    auto result = env->NewStringUTF(refreshToken.c_str());
    if (result) refreshChanged = false;
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_music_bitchord_data_discord_LocalDiscordPresence_unlinkNative(JNIEnv*, jobject, jboolean revoke) {
    ++linkGeneration;
    if (linkedClient) {
        linkedClient->ClearRichPresence();
        linkedClient->Disconnect();
        linkedClient.reset();
    }
    if (revoke && !refreshToken.empty()) {
        revokeClient = std::make_unique<discordpp::Client>();
        revokeClient->RevokeToken(applicationId, refreshToken, [](auto result) {
            if (!result.Successful()) {
                __android_log_write(ANDROID_LOG_DEBUG, "AllCueDiscord", "Discord unlink could not revoke authorization");
            }
        });
    }
    refreshToken.clear();
    refreshChanged = false;
    linkState = LinkState::Local;
}

extern "C" JNIEXPORT void JNICALL
Java_com_music_bitchord_data_discord_LocalDiscordPresence_publish(
    JNIEnv* env, jobject, jobjectArray fields, jlong start, jlong end, jstring kind, jboolean leadWithSong
) {
    if (linkState != LinkState::Ready || !linkedClient) return;
    discordpp::Activity activity;
    const char* kindChars = env->GetStringUTFChars(kind, nullptr);
    const std::string activityKind = kindChars ? kindChars : "";
    if (kindChars) env->ReleaseStringUTFChars(kind, kindChars);
    auto type = discordpp::ActivityTypes::Listening;
    if (activityKind == "playing") type = discordpp::ActivityTypes::Playing;
    if (activityKind == "watching") type = discordpp::ActivityTypes::Watching;
    if (activityKind == "competing") type = discordpp::ActivityTypes::Competing;
    activity.SetType(type);
    activity.SetName(field(env, fields, 2));
    activity.SetDetails(field(env, fields, 0));
    const auto artistName = field(env, fields, 1);
    if (!artistName.empty()) activity.SetState(artistName);
    activity.SetStatusDisplayType(leadWithSong || artistName.empty()
        ? discordpp::StatusDisplayTypes::Details : discordpp::StatusDisplayTypes::State);
    discordpp::ActivityAssets assets;
    const auto artwork = field(env, fields, 3);
    const auto quality = field(env, fields, 4);
    if (!artwork.empty()) assets.SetLargeImage(artwork);
    if (!quality.empty()) assets.SetLargeText(quality);
    if (!artwork.empty() || !quality.empty()) activity.SetAssets(assets);
    addButton(activity, field(env, fields, 5), field(env, fields, 6));
    addButton(activity, field(env, fields, 7), field(env, fields, 8));
    discordpp::ActivityTimestamps timestamps;
    timestamps.SetStart(static_cast<uint64_t>(start));
    if (end > start) timestamps.SetEnd(static_cast<uint64_t>(end));
    activity.SetTimestamps(timestamps);
    linkedClient->UpdateRichPresence(activity, [](const discordpp::ClientResult& result) {
        if (!result.Successful()) {
            __android_log_write(ANDROID_LOG_DEBUG, "AllCueDiscord", "Rich Presence update failed");
        }
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_music_bitchord_data_discord_LocalDiscordPresence_clearNative(JNIEnv*, jobject) {
    if (linkedClient && linkState == LinkState::Ready) linkedClient->ClearRichPresence();
}

extern "C" JNIEXPORT void JNICALL
Java_com_music_bitchord_data_discord_LocalDiscordPresence_pumpNative(JNIEnv*, jobject) {
    discordpp::RunCallbacks();
    if (linkState == LinkState::Error && linkedClient) {
        linkedClient->Disconnect();
        linkedClient.reset();
    }
}
