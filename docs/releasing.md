# Make a release

A release is the exact file that passed the tests, not one that was built again later.

1. Put the number into `VERSION` in `FabricLoaderImpl` (`0.18.6+weft.N`), and write `docs/releases/weft.N.md`: what is new,
   which tests passed with which numbers, what is known to be different from stock Fabric.
2. Build with `WEFT_RELEASE=1 ./gradlew clean build`. Without that variable the version ends in `.dev`.
3. Run the tests that [testing.md](testing.md#tests) asks for with this file, and keep it.
4. Tag the commit `weft.N` and push the tag. GitHub builds the same commit and puts the zip and its checksum into a draft.
   Nobody else can see a draft.
5. Download the zip of the draft and compare it: `tools/same_files.py TESTED.zip DRAFT.zip` has to say that the contents
   are the same. If it does not, find out why before anything else.
6. Publish the draft, and install it from there once, as [install.md](install.md) says, on a copy of a world.

To see whether the release build still works without making a release, start the workflow `Release` by hand on GitHub. It
builds and stores the files, and makes no draft.
