package com.retroarch.browser.mainmenu;

import java.io.File;

final class GameEntry
{
	private final File file;
	private final String systemLabel;
	private final String suggestedCoreFile;

	GameEntry(File file, String systemLabel, String suggestedCoreFile)
	{
		this.file = file;
		this.systemLabel = systemLabel;
		this.suggestedCoreFile = suggestedCoreFile;
	}

	File getFile()
	{
		return file;
	}

	String getDisplayName()
	{
		String name = file.getName();
		int dot = name.lastIndexOf('.');
		return dot > 0 ? name.substring(0, dot) : name;
	}

	String getDirectoryPath()
	{
		File parent = file.getParentFile();
		return parent != null ? parent.getAbsolutePath() : file.getAbsolutePath();
	}

	String getSystemLabel()
	{
		return systemLabel;
	}

	String getSuggestedCoreFile()
	{
		return suggestedCoreFile;
	}
}
