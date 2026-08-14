{
  description = "android-base — complete, reproducible Android toolchain (JDK + SDK)";

  inputs = {
    # Pinned to the exact revision this project was verified against. Bump it
    # deliberately with `nix flake update`, never implicitly.
    nixpkgs.url = "github:NixOS/nixpkgs/ee48b147c18c7de1e6ec97dc74792be42724bed1";
    flake-utils.url = "github:numtide/flake-utils";
  };

  outputs = { self, nixpkgs, flake-utils }:
    flake-utils.lib.eachDefaultSystem (system:
      let
        pkgs = import nixpkgs {
          inherit system;
          config = {
            # The Android SDK is unfree and its licence must be accepted here,
            # not in a global nixpkgs config, so the shell is self-contained.
            allowUnfree = true;
            android_sdk.accept_license = true;
          };
        };

        # Keep in lockstep with gradle/libs.versions.toml.
        # NOTE the minor version: the platform package is "37.0", not "37".
        platformVersion = "37.0";
        buildToolsVersion = "37.0.0";

        androidComposition = pkgs.androidenv.composeAndroidPackages {
          cmdLineToolsVersion = "20.0";
          platformToolsVersion = "37.0.0";
          buildToolsVersions = [ buildToolsVersion ];
          platformVersions = [ platformVersion ];

          # AGP cannot download anything into a read-only /nix/store SDK, so
          # every component the build needs must be declared right here.
          includeEmulator = false;
          includeSystemImages = false;
          includeNDK = false;
        };

        androidSdk = androidComposition.androidsdk;
        androidSdkRoot = "${androidSdk}/libexec/android-sdk";
      in
      {
        devShells.default = pkgs.mkShell {
          packages = [
            pkgs.jdk21
            androidSdk
            pkgs.android-tools # adb, fastboot
            pkgs.kotlin-language-server
            pkgs.ktlint
          ];

          JAVA_HOME = "${pkgs.jdk21}";
          ANDROID_HOME = androidSdkRoot;
          ANDROID_SDK_ROOT = androidSdkRoot;

          # AGP resolves aapt2 from Maven by default and then fails to exec the
          # downloaded binary, because a generic ELF cannot run unpatched on
          # NixOS. Point it at the patched aapt2 from the Nix build-tools.
          GRADLE_OPTS =
            "-Dorg.gradle.project.android.aapt2FromMavenOverride=" +
            "${androidSdkRoot}/build-tools/${buildToolsVersion}/aapt2";

          shellHook = ''
            echo "android-base | JDK 21 | platform ${platformVersion} | build-tools ${buildToolsVersion}"
            echo "ANDROID_HOME=$ANDROID_HOME"
          '';
        };

        # Emulator pulled into its own shell: the system image is a multi-GB
        # download that day-to-day compile/test work does not need.
        # Use with: nix develop .#emulator
        devShells.emulator =
          let
            withEmulator = pkgs.androidenv.composeAndroidPackages {
              cmdLineToolsVersion = "20.0";
              platformToolsVersion = "37.0.0";
              buildToolsVersions = [ buildToolsVersion ];
              platformVersions = [ platformVersion ];
              includeEmulator = true;
              includeSystemImages = true;
              systemImageTypes = [ "google_apis_playstore" ];
              abiVersions = [ "x86_64" ];
              includeNDK = false;
            };
            root = "${withEmulator.androidsdk}/libexec/android-sdk";
          in
          pkgs.mkShell {
            packages = [ pkgs.jdk21 withEmulator.androidsdk pkgs.android-tools ];
            JAVA_HOME = "${pkgs.jdk21}";
            ANDROID_HOME = root;
            ANDROID_SDK_ROOT = root;
            GRADLE_OPTS =
              "-Dorg.gradle.project.android.aapt2FromMavenOverride=" +
              "${root}/build-tools/${buildToolsVersion}/aapt2";
          };
      });
}
