package com.retroarch.browser.mainmenu;

import android.os.Environment;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class LocalGameScanner
{
	static final String CORE_FCEUMM = "fceumm_libretro_android.so";
	static final String CORE_SNES9X = "snes9x_libretro_android.so";

	private static final int MAX_SCAN_DEPTH = 2;
	private static final int MAX_GAMES = 500;
	private static final int MAX_ZIP_ENTRIES_TO_INSPECT = 128;

	private static final Set<String> NES_EXTENSIONS = extensionSet("nes", "fds", "unf", "unif");
	private static final Set<String> SNES_EXTENSIONS = extensionSet("sfc", "smc", "fig", "bs");
	private static final Set<String> ARCHIVE_EXTENSIONS = extensionSet("zip", "7z");

	private LocalGameScanner()
	{
	}

	static List<GameEntry> scan()
	{
		File storage = Environment.getExternalStorageDirectory();
		File primaryLibrary = new File(storage, "RetroArch/games");
		if (!primaryLibrary.exists())
			primaryLibrary.mkdirs();

		File testLibrary = new File(Environment.getExternalStoragePublicDirectory(
				Environment.DIRECTORY_DOWNLOADS), "RetroArchTest");

		List<GameEntry> result = new ArrayList<GameEntry>();
		Set<String> seenPaths = new HashSet<String>();
		scanDirectory(primaryLibrary, 0, result, seenPaths);
		if (result.size() < MAX_GAMES)
			scanDirectory(testLibrary, 0, result, seenPaths);

		Collections.sort(result, new Comparator<GameEntry>()
		{
			@Override
			public int compare(GameEntry left, GameEntry right)
			{
				return left.getDisplayName().compareToIgnoreCase(right.getDisplayName());
			}
		});

		return result;
	}

	private static void scanDirectory(File directory, int depth, List<GameEntry> result,
			Set<String> seenPaths)
	{
		if (directory == null || !directory.isDirectory() || depth > MAX_SCAN_DEPTH
				|| result.size() >= MAX_GAMES)
			return;

		File[] files;
		try
		{
			files = directory.listFiles();
		}
		catch (SecurityException e)
		{
			return;
		}

		if (files == null)
			return;

		for (File file : files)
		{
			if (result.size() >= MAX_GAMES)
				return;

			if (file.isDirectory())
			{
				scanDirectory(file, depth + 1, result, seenPaths);
				continue;
			}

			String extension = getExtension(file.getName());
			if (!NES_EXTENSIONS.contains(extension) && !SNES_EXTENSIONS.contains(extension)
					&& !ARCHIVE_EXTENSIONS.contains(extension))
				continue;

			String uniquePath;
			try
			{
				uniquePath = file.getCanonicalPath();
			}
			catch (IOException e)
			{
				uniquePath = file.getAbsolutePath();
			}

			if (!seenPaths.add(uniquePath))
				continue;

			result.add(createEntry(file, extension));
		}
	}

	private static GameEntry createEntry(File file, String extension)
	{
		if (NES_EXTENSIONS.contains(extension))
			return new GameEntry(file, "FC / NES", CORE_FCEUMM);
		if (SNES_EXTENSIONS.contains(extension))
			return new GameEntry(file, "SFC / SNES", CORE_SNES9X);

		if ("zip".equals(extension))
		{
			String archiveCore = inspectZipCore(file);
			if (CORE_FCEUMM.equals(archiveCore))
				return new GameEntry(file, "FC / NES", archiveCore);
			if (CORE_SNES9X.equals(archiveCore))
				return new GameEntry(file, "SFC / SNES", archiveCore);
		}

		return new GameEntry(file, "压缩包 / 街机", null);
	}

	private static String inspectZipCore(File file)
	{
		ZipFile zipFile = null;
		try
		{
			zipFile = new ZipFile(file);
			int inspected = 0;
			java.util.Enumeration<? extends ZipEntry> entries = zipFile.entries();
			while (entries.hasMoreElements() && inspected < MAX_ZIP_ENTRIES_TO_INSPECT)
			{
				ZipEntry entry = entries.nextElement();
				if (entry.isDirectory())
					continue;
				inspected++;
				String extension = getExtension(entry.getName());
				if (NES_EXTENSIONS.contains(extension))
					return CORE_FCEUMM;
				if (SNES_EXTENSIONS.contains(extension))
					return CORE_SNES9X;
			}
		}
		catch (IOException ignored)
		{
			// Invalid or inaccessible archives remain selectable via the manual core picker.
		}
		finally
		{
			if (zipFile != null)
			{
				try
				{
					zipFile.close();
				}
				catch (IOException ignored)
				{
				}
			}
		}
		return null;
	}

	private static Set<String> extensionSet(String... extensions)
	{
		Set<String> result = new HashSet<String>();
		Collections.addAll(result, extensions);
		return result;
	}

	private static String getExtension(String name)
	{
		int dot = name.lastIndexOf('.');
		if (dot < 0 || dot == name.length() - 1)
			return "";
		return name.substring(dot + 1).toLowerCase(Locale.US);
	}
}
