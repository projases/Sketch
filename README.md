# Sketch 

This started as sketch-messaging app, where one would send a sketch and it would render on another phone's lockscreen wallpaper. Unfortunately, HyperOS doesn't allow this, unless you go through the settings, and not even my gf wanted to go through them😅, so now we are having three deliveries: 

1. Big notification
2. Widget
3. Wallpaper



<p align="center">
  <img src="./sketch-functionality.gif" width="500" alt="Sending a sketch to another phone's lock screen" />
</p>

This also means we need a bit more architecture as the app becomes more complex. Following the MVVM pattern, with a shared incoming pipeline for foreground and background delivery:

```mermaid
flowchart TB
    subgraph ui["UI layer"]
        note["NoteScreen.kt<br/>drawing &amp; controls"]
        vm["NoteViewModel.kt<br/>UI state + foreground listener"]
        note -->|"state / events"| vm
    end

    subgraph data["Data layer"]
        repo["SketchRepository.kt<br/>Firestore: upload, listen, getLatest"]
        cache["SketchCache.kt<br/>PNG + lastAppliedAt"]
    end

    delivery["SketchDelivery.kt<br/>handleIncoming: dedupe + cache"]

    subgraph outputs["System outputs"]
        wallpaper["WallpaperController.kt"]
        widget["SketchWidget"]
        notifier["SketchNotifier.kt (M2)"]
    end

    fcm["FirebaseMessagingService (M3)"]

    vm -->|"uploadSketch / listenForSketches"| repo
    vm -->|"handleIncoming"| delivery
    fcm -->|"getLatest"| repo
    fcm -->|"handleIncoming"| delivery
    delivery --> cache
    delivery --> wallpaper
    delivery --> widget
    delivery --> notifier
```
