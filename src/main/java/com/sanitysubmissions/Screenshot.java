package com.sanitysubmissions;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import lombok.Value;
import net.runelite.client.util.ImageUtil;

/** Kept compressed, because an uncompressed 4K frame is over 30 MB. */
@Value
class Screenshot
{
	private static final int PREVIEW_WIDTH = 200;
	/** Discord refuses uploads over 10 MB. */
	private static final int MAX_BYTES = 9 * 1024 * 1024;

	byte[] png;
	BufferedImage preview;

	static Screenshot of(BufferedImage frame) throws IOException
	{
		BufferedImage image = frame;
		byte[] png = encode(image);
		while (png.length > MAX_BYTES)
		{
			image = ImageUtil.resizeImage(image, image.getWidth() * 3 / 4, image.getHeight() * 3 / 4);
			png = encode(image);
		}
		int previewHeight = Math.max(1, frame.getHeight() * PREVIEW_WIDTH / frame.getWidth());
		return new Screenshot(png, ImageUtil.resizeImage(frame, PREVIEW_WIDTH, previewHeight));
	}

	private static byte[] encode(BufferedImage image) throws IOException
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(image, "png", out);
		return out.toByteArray();
	}
}
