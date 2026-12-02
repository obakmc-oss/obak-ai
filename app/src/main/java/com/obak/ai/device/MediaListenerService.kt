package com.obak.ai.device

import android.service.notification.NotificationListenerService

/**
 * এই সেবার মাধ্যমে OBAK অন্য অ্যাপের মিডিয়া সেশন দেখার অনুমতি পায়।
 * ফোনের Settings > বিজ্ঞপ্তি অ্যাক্সেস থেকে এটা চালু করতে হবে।
 */
class MediaListenerService : NotificationListenerService()